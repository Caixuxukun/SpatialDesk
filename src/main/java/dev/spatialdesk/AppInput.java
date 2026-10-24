package dev.spatialdesk;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** Only spatial chrome uses the crosshair. Applications receive real input after handoff. */
public final class AppInput {
    private final SpatialDesk desk;
    private boolean dragging,controlClick;
    public AppInput(SpatialDesk desk){this.desk=desk;}
    public boolean capturing(){return VddInput.active();}
    private boolean ready(){var mc=Minecraft.getInstance();return mc.player!=null&&mc.level!=null&&mc.gui.screen()==null&&mc.isWindowActive();}
    public void tick(){
        if(!ready()&&dragging){desk.held=null;dragging=false;desk.changed();}
    }
    public boolean mouse(int button,int action){
        if(button!=InputConstants.MOUSE_BUTTON_LEFT)return false;
        if(action==InputConstants.RELEASE&&(dragging||controlClick)){
            if(dragging){desk.held=null;dragging=false;desk.changed();}controlClick=false;return true;
        }
        if(!ready()||action!=InputConstants.PRESS||desk.held!=null)return false;
        var panel=desk.targeted();var player=Minecraft.getInstance().player;
        int control=panel==null?0:panel.control(player.getEyePosition(),player.getLookAngle());
        if(control==1){desk.hold(panel);dragging=true;return true;}
        if(control==2){desk.remove(panel);controlClick=true;return true;}
        return false;
    }
    public boolean key(int action,KeyEvent event){
        if(desk.keyboard==null||!desk.keyboard.matches(event)||!ready()||desk.held!=null)return false;
        var panel=desk.targeted();if(panel==null||panel.window==null||!VddPrototype.active(panel))return false;
        if(action==InputConstants.PRESS)VddInput.enter(panel,HostKey.windowsScan(event.key()));
        return true;
    }
    public void release(){}
}
