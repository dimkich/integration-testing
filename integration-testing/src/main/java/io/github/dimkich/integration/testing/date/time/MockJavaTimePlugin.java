package io.github.dimkich.integration.testing.date.time;

import eu.ciechanowiec.sneakyfun.SneakyFunction;
import eu.ciechanowiec.sneakyfun.SneakySupplier;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin;
import io.github.dimkich.integration.testing.util.ByteBuddyUtils;
import lombok.Getter;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.field.FieldList;
import net.bytebuddy.description.method.MethodList;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.pool.TypePool;
import net.bytebuddy.utility.OpenedClassReader;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.TimeZone;

import static net.bytebuddy.matcher.ElementMatchers.*;

/**
 * Instrumentation plugin that replaces the system clock with the date and time
 * configured by the test when the test class is annotated with {@link MockJavaTime}.
 */
public class MockJavaTimePlugin implements InstrumentationPlugin {

    @Getter
    private static boolean initialized = false;
    private static Method realGetNanoTimeAdjustmentMethod;
    private static Method realGetDefaultRefMethod;

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return testClass.getAnnotation(MockJavaTime.class) != null;
    }

    @Override
    public AgentBuilder configureBuilder(Class<?> testClass, AgentBuilder builder) throws Exception {
        if (!initialized) {
            initialize();
            initialized = true;
        }

        MockJavaTime mockJavaTime = testClass.getAnnotation(MockJavaTime.class);

        Method currentTimeMillis = System.class.getMethod("currentTimeMillis");
        Method newCurrentTimeMillis = JavaTimeAdvice.class.getMethod("currentTimeMillis");
        Method newGetNanoTimeAdjustment = JavaTimeAdvice.class.getMethod("getNanoTimeAdjustment", long.class);
        Method newGetDefaultRef = JavaTimeAdvice.class.getMethod("getDefaultRef");

        String[] coreClasses = new String[]{Date.class.getName(), GregorianCalendar.class.getName(),
                "java.util.JapaneseImperialCalendar", "sun.util.calendar.AbstractCalendar",
                "sun.util.calendar.Gregorian", "sun.util.calendar.JulianCalendar",
                "sun.util.calendar.ZoneInfo", "sun.util.calendar.ZoneInfoFile"};

        AsmVisitorWrapper currentTimeMillisSubstitution = staticMethodSubstitution(
                currentTimeMillis, newCurrentTimeMillis);
        AsmVisitorWrapper getNanoTimeAdjustmentSubstitution = staticMethodSubstitution(
                realGetNanoTimeAdjustmentMethod, newGetNanoTimeAdjustment);
        AsmVisitorWrapper getDefaultRefSubstitution = staticMethodSubstitution(
                realGetDefaultRefMethod, newGetDefaultRef);

        builder = builder
                .type(namedOneOf(coreClasses).or(nameStartsWith(Clock.class.getName())))
                .transform((b, td, cl, module, domain) -> b
                        .visit(currentTimeMillisSubstitution)
                        .visit(ByteBuddyUtils.getParameterWritingVisitorWrapper().apply(td)))
                .type(named(Clock.class.getName()))
                .transform((b, td, cl, module, domain) -> b
                        .visit(getNanoTimeAdjustmentSubstitution)
                        .visit(ByteBuddyUtils.getParameterWritingVisitorWrapper().apply(td)))
                .type(namedOneOf(Calendar.class.getName(), Date.class.getName(), GregorianCalendar.class.getName(),
                        TimeZone.class.getName()))
                .transform((b, td, cl, module, domain) -> b
                        .visit(getDefaultRefSubstitution)
                        .visit(ByteBuddyUtils.getParameterWritingVisitorWrapper().apply(td)));

        if (mockJavaTime.value().length > 0) {
            ElementMatcher.Junction<TypeDescription> matcher = ByteBuddyUtils.prefixesMatchBytecode(
                    testClass.getClassLoader(), mockJavaTime.value(),
                    MockJavaTimePlugin::referencesCurrentTimeMillis);
            builder = builder
                    .type(matcher)
                    .transform((b, td, cl, module, domain) -> b
                            .visit(currentTimeMillisSubstitution)
                            .visit(ByteBuddyUtils.getParameterWritingVisitorWrapper().apply(td)));
        }

        return builder;
    }

    @Override
    public void onSpringContextReady(org.springframework.beans.factory.BeanFactory beanFactory) {
        if (!initialized) {
            return;
        }
        DateTimeService dateTimeService = beanFactory.getBean(DateTimeService.class);
        JavaTimeAdvice.setCallRealMethod(() -> !StubAnswer.isEnabled());
        JavaTimeAdvice.setCurrentTimeMillis(() -> dateTimeService.getDateTime().toInstant().toEpochMilli());
        JavaTimeAdvice.setGetNanoTimeAdjustment(o -> ChronoUnit.NANOS.between(Instant.ofEpochSecond(o),
                dateTimeService.getDateTime().toInstant()));
        JavaTimeAdvice.setGetDefaultRef(() -> TimeZone.getTimeZone(dateTimeService.getDateTime().getOffset()));
    }

    @Override
    public void cleanup() {
        if (initialized) {
            JavaTimeAdvice.setCallRealMethod(null);
            JavaTimeAdvice.setCurrentTimeMillis(null);
            JavaTimeAdvice.setGetNanoTimeAdjustment(null);
            JavaTimeAdvice.setGetDefaultRef(null);
            initialized = false;
        }
    }

    private static boolean referencesCurrentTimeMillis(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        CurrentTimeMillisVisitor visitor = new CurrentTimeMillisVisitor();
        reader.accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return visitor.found;
    }

    private static final class CurrentTimeMillisVisitor extends ClassVisitor {
        private static final String SYSTEM_CLASS = "java/lang/System";
        private static final String METHOD_NAME = "currentTimeMillis";
        private static final String METHOD_DESCRIPTOR = "()J";

        private boolean found;

        private CurrentTimeMillisVisitor() {
            super(OpenedClassReader.ASM_API);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                         String[] exceptions) {
            return new MethodVisitor(OpenedClassReader.ASM_API) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                                            boolean isInterface) {
                    if (matches(owner, name, descriptor)) {
                        found = true;
                    }
                }
            };
        }

        private static boolean matches(String owner, String name, String descriptor) {
            return SYSTEM_CLASS.equals(owner) && METHOD_NAME.equals(name) && METHOD_DESCRIPTOR.equals(descriptor);
        }
    }

    private static AsmVisitorWrapper staticMethodSubstitution(Method source, Method replacement) {
        if (!Modifier.isStatic(source.getModifiers()) || !Modifier.isStatic(replacement.getModifiers())) {
            throw new IllegalArgumentException("Only static methods can be substituted: " + source);
        }
        String owner = Type.getInternalName(source.getDeclaringClass());
        String name = source.getName();
        String descriptor = Type.getMethodDescriptor(source);
        String replacementOwner = Type.getInternalName(replacement.getDeclaringClass());
        String replacementName = replacement.getName();
        return new AsmVisitorWrapper.AbstractBase() {
            @Override
            @SuppressWarnings("NullableProblems")
            public ClassVisitor wrap(TypeDescription instrumentedType, ClassVisitor classVisitor,
                                     Implementation.Context implementationContext, TypePool typePool,
                                     FieldList<FieldDescription.InDefinedShape> fields, MethodList<?> methods,
                                     int writerFlags, int readerFlags) {
                return new ClassVisitor(OpenedClassReader.ASM_API, classVisitor) {
                    @Override
                    public MethodVisitor visitMethod(int access, String methodName, String methodDescriptor,
                                                     String signature, String[] exceptions) {
                        MethodVisitor delegate = super.visitMethod(access, methodName, methodDescriptor,
                                signature, exceptions);
                        return new MethodVisitor(OpenedClassReader.ASM_API, delegate) {
                            @Override
                            public void visitMethodInsn(int opcode, String methodOwner, String methodName,
                                                        String methodDescriptor, boolean isInterface) {
                                if (opcode == Opcodes.INVOKESTATIC && owner.equals(methodOwner)
                                        && name.equals(methodName) && descriptor.equals(methodDescriptor)) {
                                    super.visitMethodInsn(Opcodes.INVOKESTATIC, replacementOwner,
                                            replacementName, descriptor, false);
                                } else {
                                    super.visitMethodInsn(opcode, methodOwner, methodName, methodDescriptor,
                                            isInterface);
                                }
                            }
                        };
                    }
                };
            }
        };
    }

    private static void initialize() throws Exception {
        realGetNanoTimeAdjustmentMethod = ByteBuddyUtils.makeAccessible(Class.forName("jdk.internal.misc.VM")
                .getDeclaredMethod("getNanoTimeAdjustment", long.class));
        JavaTimeAdvice.setRealGetNanoTimeAdjustment(SneakyFunction
                .sneaky(o -> (Long) realGetNanoTimeAdjustmentMethod.invoke(null, o)));

        realGetDefaultRefMethod = ByteBuddyUtils.makeAccessible(TimeZone.class.getDeclaredMethod("getDefaultRef"));
        JavaTimeAdvice.setRealGetDefaultRef(SneakySupplier.sneaky(() -> (TimeZone) realGetDefaultRefMethod.invoke(null)));
    }
}
