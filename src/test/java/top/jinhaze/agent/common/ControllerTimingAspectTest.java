package top.jinhaze.agent.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.bind.annotation.RestController;

@ExtendWith(OutputCaptureExtension.class)
class ControllerTimingAspectTest {
    private final TestController controller = proxy();

    private static TestController proxy() {
        var factory = new AspectJProxyFactory(new TestController());
        factory.addAspect(new ControllerTimingAspect());
        return factory.getProxy();
    }

    @Test
    void logsCompletionAndPreservesReturnValue(CapturedOutput output) {
        assertEquals("ok", controller.success());
        assertTrue(output.getOut().contains("TestController.success()"));
        assertTrue(output.getOut().contains("outcome=success, elapsedMs="));
    }

    @Test
    void logsFailureAndRethrowsOriginalException(CapturedOutput output) {
        assertSame(TestController.FAILURE, assertThrows(IllegalStateException.class, controller::failure));
        assertTrue(output.getOut().contains("outcome=failure, elapsedMs="));
        assertTrue(output.getOut().contains("exceptionType=IllegalStateException"));
    }

    @RestController
    public static class TestController {
        static final IllegalStateException FAILURE = new IllegalStateException("test failure");

        public String success() { return "ok"; }

        public String failure() { throw FAILURE; }
    }
}
