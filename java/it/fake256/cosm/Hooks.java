package it.fake256.cosm;

import android.util.Log;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Logica degli hook (stessa cosmetica del modulo Xposed fake256):
 * storage 128 -> 256 GB (x2 lineare) e RAM 4 -> 8 GB.
 */
public final class Hooks {
    public static final String TAG = "FAKE256";
    public static final int ID_BOOT = 1;
    public static final int ID_TOTAL_MEMORY = 2;
    public static final int ID_AVAIL_MEMORY = 3;
    public static final int ID_HANDLE_TASK = 4;
    public static final int ID_RAM_CARD = 5;
    public static final int ID_ASDM_S = 6;
    public static final int ID_ASDM_MUL = 7;
    public static final int ID_STORAGE_STATS = 8;
    public static final int ID_CATEGORY = 9;
    public static final int ID_OTHER = 10;

    private static final long FAKE_TOTAL = 256_000_000_000L;

    private Hooks() {
    }

    static void log(String s) {
        Log.i(TAG, s);
    }

    private static Object inv(Method m, Object receiver, Object... params) throws Throwable {
        try {
            return m.invoke(receiver, params);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    public static Object dispatch(int id, Method backup, Object extra, Object[] args) throws Throwable {
        switch (id) {
            case ID_BOOT: {
                Object r = inv(backup, args[0], args[1]);
                try {
                    Installer.onAppCreated(args[1]);
                } catch (Throwable t) {
                    log("onAppCreated err " + t);
                }
                return r;
            }
            case ID_TOTAL_MEMORY:
                return FAKE_TOTAL;
            case ID_AVAIL_MEMORY: {
                long v = (Long) inv(backup, null);
                return v > 0 ? v * 2 : v;
            }
            case ID_HANDLE_TASK: {
                String ram = (String) args[2];
                String nv = doubleFirstNumber(ram);
                log("RAM " + ram + " -> " + nv);
                return inv(backup, args[0], args[1], nv);
            }
            case ID_RAM_CARD: {
                Object card = args[1];
                Object r = inv(backup, args[0], card);
                String v = (String) card.getClass().getMethod("getValue").invoke(card);
                String nv = doubleFirstNumber(v);
                if (nv != null && !nv.equals(v)) {
                    card.getClass().getMethod("setValue", String.class).invoke(card, nv);
                    log("RAM card " + v + " -> " + nv);
                }
                return r;
            }
            case ID_ASDM_S:
                return FAKE_TOTAL;
            case ID_ASDM_MUL: {
                long v = (Long) inv(backup, args[0]);
                return v > 0 ? v * 2 : v;
            }
            case ID_STORAGE_STATS: {
                long v = (Long) inv(backup, args[0]);
                return v > 0 ? v * 2 : v;
            }
            case ID_CATEGORY:
                return category(backup, args);
            case ID_OTHER:
                return other(backup, args);
            default:
                return null;
        }
    }

    private static Object category(Method backup, Object[] args) throws Throwable {
        Object vm = args[0];
        Object l0 = args[1];
        inv(backup, vm, l0);
        String name = (String) l0.getClass().getMethod("name").invoke(l0);
        String setter;
        if ("PICTURE".equals(name)) setter = "u";
        else if ("AUDIO".equals(name)) setter = "A";
        else if ("VIDEO".equals(name)) setter = "z";
        else if ("APK".equals(name)) setter = "p";
        else if ("DOC".equals(name)) setter = "s";
        else return null;
        Object info;
        try {
            info = l0.getClass().getMethod("b").invoke(l0);
        } catch (NoSuchMethodException e) {
            info = l0.getClass().getMethod("a").invoke(l0);
        }
        Field fc = info.getClass().getField("c");
        Field fd = info.getClass().getField("d");
        long size = fc.getLong(info);
        long work = fd.getLong(info);
        if (size <= 0) return null;
        Field fa = vm.getClass().getDeclaredField("a");
        fa.setAccessible(true);
        Object si = fa.get(vm);
        Method set = si.getClass().getMethod(setter, long.class, long.class);
        set.setAccessible(true);
        set.invoke(si, size * 2, work * 2);
        log("detail " + name + " " + size + " -> " + (size * 2));
        return null;
    }

    private static Object other(Method backup, Object[] args) throws Throwable {
        Object group = args[0];
        Object si = args[1];
        Class<?> siCls = si.getClass();
        Object ctx = group.getClass().getMethod("getContext").invoke(group);
        Class<?> asdm = Class.forName("com.miui.optimizecenter.storage.AppSystemDataManager",
                false, group.getClass().getClassLoader());
        Method k = asdm.getMethod("k", android.content.Context.class);
        k.setAccessible(true);
        Object mgr = k.invoke(null, ctx);
        long total = (Long) asdm.getMethod("s").invoke(mgr);
        long avail = (Long) asdm.getMethod("f").invoke(mgr);
        long used = Math.max(0L, total - avail);
        long sum = 0;
        for (String g : new String[]{"k", "b", "f", "o", "n", "a", "d"}) {
            sum += (Long) siCls.getMethod(g).invoke(si);
        }
        long other = Math.max(0L, used - sum);
        Method w = siCls.getMethod("w", long.class);
        w.setAccessible(true);
        w.invoke(si, other);
        log("detail OTHER " + other + " (used=" + used + " sum=" + sum + ")");
        return inv(backup, group, si);
    }

    private static String doubleFirstNumber(String s) {
        if (s == null) return null;
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]+(?:[.,][0-9]+)?)").matcher(s);
            if (!m.find()) return s;
            String num = m.group(1);
            char sep = num.indexOf(',') >= 0 ? ',' : '.';
            String[] parts = num.split("[.,]");
            int decimals = parts.length > 1 ? parts[1].length() : 0;
            double v = Double.parseDouble(parts[0] + (parts.length > 1 ? "." + parts[1] : ""));
            double d = v * 2.0;
            String out = decimals > 0
                    ? String.format(java.util.Locale.US, "%." + decimals + "f", d)
                    : String.format(java.util.Locale.US, "%.0f", d);
            if (sep == ',') out = out.replace('.', ',');
            return s.substring(0, m.start(1)) + out + s.substring(m.end(1));
        } catch (Throwable t) {
            return s;
        }
    }
}
