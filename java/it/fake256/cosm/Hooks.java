package it.fake256.cosm;

import android.util.Log;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Logica degli hook (stessa cosmetica del modulo Xposed fake256):
 * storage 128 -> 256 GB (x2 lineare) e RAM 4 -> 8 GB.
 *
 * LSPlant passa in args[] il receiver (this) come primo elemento per i metodi
 * non statici e nessun placeholder per quelli statici: calcoliamo l'offset con
 * baseOf() invece di assumere sempre args[0] = this.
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

    /**
     * 1 se args[0] e' il receiver (metodo non statico), 0 se il metodo e' statico.
     * Non usiamo Modifier.isStatic: il Method backup restituito da LSPlant puo'
     * riportare flag di accesso sintetici non affidabili. LSPlant passa un
     * elemento in piu' (this) solo per i metodi non statici.
     */
    private static int baseOf(Method backup, Object[] args) {
        if (backup == null || args == null) return 0;
        int n = backup.getParameterTypes().length;
        return args.length > n ? 1 : 0;
    }

    public static Object dispatch(int id, Method backup, Object extra, Object[] args) throws Throwable {
        switch (id) {
            case ID_BOOT: {
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                Object r = inv(backup, receiver, args[base]);
                try {
                    Installer.onAppCreated(args[base]);
                } catch (Throwable t) {
                    log("onAppCreated err " + t);
                }
                return r;
            }
            case ID_TOTAL_MEMORY:
                return FAKE_TOTAL;
            case ID_AVAIL_MEMORY: {
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                long v = (Long) inv(backup, receiver);
                return v > 0 ? v * 2 : v;
            }
            case ID_HANDLE_TASK: {
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                Object orig = args[base + 1];
                String ram = orig instanceof String ? (String) orig : null;
                String nv = doubleFirstNumber(ram);
                log("RAM " + ram + " -> " + nv);
                Object newArg = (ram != null && nv != null) ? nv : orig;
                return inv(backup, receiver, args[base], newArg);
            }
            case ID_RAM_CARD: {
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                Object card = args[base];
                Object r = inv(backup, receiver, card);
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
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                long v = (Long) inv(backup, receiver);
                return v > 0 ? v * 2 : v;
            }
            case ID_STORAGE_STATS: {
                int base = baseOf(backup, args);
                Object receiver = base == 1 ? args[0] : null;
                long v = (Long) inv(backup, receiver);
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
        int base = baseOf(backup, args);
        Object vm = base == 1 ? args[0] : null;
        Object l0 = args[base];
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
        int base = baseOf(backup, args);
        Object group = base == 1 ? args[0] : null;
        Object si = args[base];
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
