package it.fake256.cosm;

import java.lang.reflect.Method;

/**
 * Oggetto hooker passato a LSPlant. LSPlant genera una classe stub che, quando il metodo
 * target viene chiamato, invoca callback(Object[] args) su questo oggetto.
 */
public class Hooker {
    public Method backup;
    public int id;
    public Object extra;

    private native Method doHook(Method target, Method callback);

    public Object callback(Object[] args) throws Throwable {
        return Hooks.dispatch(id, backup, extra, args);
    }

    public static Hooker hook(Method target, int id, Object extra) {
        try {
            Hooker h = new Hooker();
            h.id = id;
            h.extra = extra;
            Method cb = Hooker.class.getDeclaredMethod("callback", Object[].class);
            Method backup = h.doHook(target, cb);
            if (backup == null) {
                Hooks.log("hook failed (null backup): " + target);
                return null;
            }
            try {
                backup.setAccessible(true);
            } catch (Throwable ignored) {
            }
            h.backup = backup;
            return h;
        } catch (Throwable t) {
            Hooks.log("hook exception for " + target + ": " + t);
            return null;
        }
    }
}
