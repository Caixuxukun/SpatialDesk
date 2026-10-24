package dev.spatialdesk;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProjectionDepthTest {
 @Test void detectsForwardOpenGlAndZeroToOne(){
  for(boolean zeroToOne:new boolean[]{false,true})assertTrue(ProjectionDepth.forward(new Matrix4f().setPerspective(1,1.6f,0.05f,512,zeroToOne)));
 }
 @Test void detectsReversedOpenGlAndZeroToOne(){
  for(boolean zeroToOne:new boolean[]{false,true})assertFalse(ProjectionDepth.forward(new Matrix4f().setPerspective(1,1.6f,512,0.05f,zeroToOne)));
 }
}
