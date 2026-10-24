package dev.spatialdesk;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class WindowShadowsTest {
    @Test void buildsShadowPipelineBeforeEnteringIrisCallback() {
        var pipeline=assertDoesNotThrow(WindowShadows::createPipeline);
        assertEquals("spatialdesk:pipeline/window_shadow",pipeline.getLocation().toString());
    }
}
