package it.fake256.cosm;

import android.app.Application;
import android.util.Log;
import java.lang.reflect.Method;

/**
 * Installa gli hook LSPlant.
 * early(): aggancia Instrumentation.callApplicationOnCreate per avere il ClassLoader
 * dell'app quando l'applicazione viene creata.
 */
public final class Installer {
    private Installer() {
    }

    private static void log(String s) {
        Log.i("FAKE256", s);
    }

    public static void early() {
        try {
            Class<?> inst = Class.forName("android.app.Instrumentation");
            Class<?> app = Class.forName("android.app.Application");
            Method m = inst.getDeclaredMethod("callApplicationOnCreate", app);
            m.setAccessible(true);
            Hooker h = Hooker.hook(m, Hooks.ID_BOOT, null);
            log("early hook " + (h != null));
        } catch (Throwable t) {
            log("early FAILED " + t);
        }
    }

    public static void onAppCreated(Object appObj) {
        try {
            Application app = (Application) appObj;
            String pkg = app.getPackageName();
            ClassLoader cl = app.getClassLoader();
            log("onAppCreated pkg=" + pkg + " cl=" + cl);
            if ("com.android.settings".equals(pkg)) installSettings(cl);
            else if ("com.miui.securitycenter".equals(pkg)) installSecurityCenter(cl);
            else if ("com.miui.cleaner".equals(pkg)) installStorageStats(cl);
        } catch (Throwable t) {
            log("onAppCreated FAILED " + t);
        }
    }

    private static Method find(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static boolean hook(Class<?> cls, String name, int id, Class<?>... params) {
        try {
            Method m = find(cls, name, params);
            if (m == null) {
                log("method not found " + cls.getName() + "." + name);
                return false;
            }
            Hooker h = Hooker.hook(m, id, null);
            log("hook " + cls.getName() + "." + name + " -> " + (h != null));
            return h != null;
        } catch (Throwable t) {
            log("hook " + name + " FAILED " + t);
            return false;
        }
    }

    private static void installSettings(ClassLoader cl) {
        try {
            Class<?> about = Class.forName("com.android.settings.device.MiuiAboutPhoneUtils", false, cl);
            hook(about, "getTotalMemoryBytes", Hooks.ID_TOTAL_MEMORY);
            hook(about, "getAvailableMemorySize", Hooks.ID_AVAIL_MEMORY);
            Class<?> dis = Class.forName("com.android.settings.device.MiuiDeviceInfoSettings", false, cl);
            hook(dis, "handleTaskResult", Hooks.ID_HANDLE_TASK, String.class, String.class);
            Class<?> card = Class.forName("com.android.settings.device.DeviceCardInfo", false, cl);
            Class<?> pres = Class.forName("com.android.settings.device.DeviceBasicInfoPresenter", false, cl);
            hook(pres, "setMemoryValueAndIndex", Hooks.ID_RAM_CARD, card);
        } catch (Throwable t) {
            log("installSettings FAILED " + t);
        }
    }

    private static void installStorageStats(ClassLoader cl) {
        try {
            Class<?> ss = Class.forName("android.app.usage.StorageStats");
            for (String n : new String[]{"getDataBytes", "getAppAccurateBytes", "getAppBytes"}) {
                hook(ss, n, Hooks.ID_STORAGE_STATS);
            }
        } catch (Throwable t) {
            log("installStorageStats FAILED " + t);
        }
    }

    private static void installSecurityCenter(ClassLoader cl) {
        try {
            Class<?> asdm = Class.forName("com.miui.optimizecenter.storage.AppSystemDataManager", false, cl);
            hook(asdm, "s", Hooks.ID_ASDM_S);
            for (String n : new String[]{"f", "i", "p", "h", "q", "n"}) {
                hook(asdm, n, Hooks.ID_ASDM_MUL);
            }
            installStorageStats(cl);
            boolean catOk = false;
            try {
                Class<?> en = Class.forName("x9.k0", false, cl);
                Class<?> vm = Class.forName("ia.i", false, cl);
                catOk = hook(vm, "x", Hooks.ID_CATEGORY, en);
            } catch (Throwable t) {
                log("new category classes missing " + t);
            }
            if (!catOk) {
                try {
                    Class<?> en = Class.forName("y9.l0", false, cl);
                    Class<?> vm = Class.forName("ja.i", false, cl);
                    catOk = hook(vm, "x", Hooks.ID_CATEGORY, en);
                } catch (Throwable t) {
                    log("old category classes missing " + t);
                }
            }
            boolean otherOk = false;
            try {
                Class<?> svg = Class.forName("com.miui.optimizecenter.widget.storage.StorageViewGroup", false, cl);
                Class<?> si = Class.forName("ka.a", false, cl);
                otherOk = hook(svg, "l", Hooks.ID_OTHER, si);
                if (!otherOk) {
                    Class<?> siOld = Class.forName("la.a", false, cl);
                    otherOk = hook(svg, "l", Hooks.ID_OTHER, siOld);
                }
            } catch (Throwable t) {
                log("new storage info class missing " + t);
            }
            if (!otherOk) {
                try {
                    Class<?> svg = Class.forName("com.miui.optimizecenter.widget.storage.StorageViewGroup", false, cl);
                    Class<?> siOld = Class.forName("la.a", false, cl);
                    otherOk = hook(svg, "l", Hooks.ID_OTHER, siOld);
                } catch (Throwable t) {
                    log("old storage info class missing " + t);
                }
            }
            log("installSecurityCenter done cat=" + catOk + " other=" + otherOk);
        } catch (Throwable t) {
            log("installSecurityCenter FAILED " + t);
        }
    }
}
