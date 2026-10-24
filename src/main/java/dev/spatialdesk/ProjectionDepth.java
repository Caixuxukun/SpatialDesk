package dev.spatialdesk;
import org.joml.Matrix4fc;
/** Derive depth order from the actual camera projection, including Iris overrides. */
final class ProjectionDepth {
 static boolean forward(Matrix4fc projection){
  float near=(-projection.m22()+projection.m32())/(-projection.m23()+projection.m33());
  float far=(-2*projection.m22()+projection.m32())/(-2*projection.m23()+projection.m33());
  return near<far;
 }
}
