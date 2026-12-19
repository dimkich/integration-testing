package io.github.dimkich.integration.testing.execution;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ClassUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.stereotype.Service;
import org.springframework.test.util.AopTestUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Single entry point for invoking a method on a Spring bean by name.
 * <p>
 * The invoker is used by test execution ({@link io.github.dimkich.integration.testing.Test}) and
 * by test execution ({@link io.github.dimkich.integration.testing.Test}), declarative test hooks
 * and initializations that call bean methods ({@code OnTableChangeInit}).
 * It provides one set of rules for all of them:
 * <ul>
 *   <li>the bean is resolved from the {@link BeanFactory} by name;</li>
 *   <li>the method is searched among public methods of the actual bean (which may be an AOP
 *       proxy) first, so proxy advice is not bypassed;</li>
 *   <li>if the proxy does not expose the method, it is searched among declared methods of the
 *       ultimate target class and its ancestors, made accessible and invoked on the target;</li>
 *   <li>an argument whose runtime value is {@code null} has no runtime type, so the
 *       corresponding parameter type is not checked;</li>
 *   <li>primitive parameter types are compared as their wrapper types, so an {@code Integer}
 *       argument can be passed to an {@code int} parameter;</li>
 *   <li>varargs are passed as an explicit array argument, exactly as declared in the test
 *       file.</li>
 * </ul>
 * <p>
 * An exception thrown by the invoked method is rethrown as {@link InvocationTargetException},
 * so the caller can decide whether to store it as the test result or to propagate it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BeanMethodInvoker {
    private final BeanFactory beanFactory;

    /**
     * Invokes the method described by the given call on the Spring bean.
     *
     * @param call bean method call; must contain a bean name and a method name
     * @return value returned by the invoked method
     * @throws InvocationTargetException if the invoked method itself throws an exception
     */
    public Object invoke(BeanMethodCall call) throws InvocationTargetException {
        if (call == null) {
            throw new IllegalStateException("Bean method call is not specified");
        }
        String beanName = call.getBean();
        if (beanName == null || beanName.isBlank()) {
            throw new IllegalStateException(String.format(
                    "Bean name is not specified for method '%s'", call.getMethod()));
        }

        Object bean = beanFactory.getBean(beanName);
        List<Object> args = call.getArgs() == null ? List.of() : call.getArgs();
        Class<?>[] argTypes = argumentTypes(args);

        Method method = findMethod(bean.getClass(), call.getMethod(), argTypes);
        if (method != null) {
            return invoke(bean, method, args, call);
        }

        Object target = AopTestUtils.getUltimateTargetObject(bean);
        method = findMethod(target.getClass(), call.getMethod(), argTypes);
        if (method == null) {
            throw new IllegalStateException(String.format(
                    "Method '%s(%s)' not found on bean '%s' (%s) nor on its target class (%s)",
                    call.getMethod(), argumentTypesToString(argTypes), beanName, bean.getClass().getName(),
                    target.getClass().getName()));
        }
        return invoke(target, method, args, call);
    }

    private Object invoke(Object target, Method method, List<Object> args, BeanMethodCall call)
            throws InvocationTargetException {
        try {
            ReflectionUtils.makeAccessible(method);
            log.debug("Invoke bean '{}' method '{}' with args {}", call.getBean(), call.getMethod(), args);
            return method.invoke(target, args.toArray());
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new IllegalStateException(String.format(
                    "Failed to invoke method '%s' on bean '%s'", call.getMethod(), call.getBean()), e);
        }
    }

    private Method findMethod(Class<?> type, String name, Class<?>[] argTypes) {
        for (Method method : type.getMethods()) {
            if (matches(method, name, argTypes)) {
                return method;
            }
        }
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (matches(method, name, argTypes)) {
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private boolean matches(Method method, String name, Class<?>[] argTypes) {
        if (!method.getName().equals(name) || method.getParameterCount() != argTypes.length) {
            return false;
        }
        Class<?>[] parameterTypes = ClassUtils.primitivesToWrappers(method.getParameterTypes());
        for (int i = 0; i < parameterTypes.length; i++) {
            if (argTypes[i] != null && !parameterTypes[i].isAssignableFrom(argTypes[i])) {
                return false;
            }
        }
        return true;
    }

    private Class<?>[] argumentTypes(List<Object> args) {
        Class<?>[] types = new Class<?>[args.size()];
        for (int i = 0; i < args.size(); i++) {
            Object arg = args.get(i);
            types[i] = arg == null ? null : arg.getClass();
        }
        return types;
    }

    private String argumentTypesToString(Class<?>[] argTypes) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < argTypes.length; i++) {
            if (i > 0) {
                result.append(", ");
            }
            result.append(argTypes[i] == null ? "null" : argTypes[i].getName());
        }
        return result.toString();
    }
}
