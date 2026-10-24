package dev.spatialdesk;
import net.minecraft.world.phys.Vec3;

/** A drag keeps its initial distance and grabbed point relative to the player's view. */
record DragAnchor(double distance,double xFraction,double yFraction) {
    static DragAnchor at(Panel panel,Vec3 eye,Vec3 look){
        double distance=panel.hit(eye,look);
        if(!Double.isFinite(distance))distance=panel.position.distanceTo(eye);
        Vec3 local=eye.add(look.scale(distance)).subtract(panel.position);
        return new DragAnchor(distance,local.dot(panel.right())/panel.width,local.dot(panel.up())/panel.height());
    }
    Vec3 position(Panel panel,Vec3 eye,Vec3 look){
        return eye.add(look.scale(distance)).subtract(panel.right().scale(xFraction*panel.width))
            .subtract(panel.up().scale(yFraction*panel.height()));
    }
}
