package fox.ryukkun_.vividmotion.platform;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

public final class Reflection {
    private Reflection() {}

    public static Method findMethod(Class<?> source, Class<?> returnType, Class<?>... params) {
        for (Method m : source.getMethods()) {
            if (Arrays.equals(m.getParameterTypes(), params) && m.getReturnType() == returnType) {
                return m;
            }
        }
        return null;
    }

    public static Field findField(Class<?> source, Class<?> fieldType) {
        for (Field f : source.getFields()) {
            if (f.getType() == fieldType) {
                return f;
            }
        }
        return null;
    }
}
