package dev.spatialdesk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
final class DisplaySettingsScreen extends Screen {
 private final Panel panel;
 private EditBox pixelsX,pixelsY;
 private String message="";
 DisplaySettingsScreen(Panel panel){super(Component.literal("独立显示器"));this.panel=panel;}
 @Override protected void init(){
  int x=width/2-130,y=height/2-40;
  pixelsX=addRenderableWidget(new EditBox(font,x,y,115,20,Component.literal("宽度（像素）")));
  pixelsY=addRenderableWidget(new EditBox(font,x+145,y,115,20,Component.literal("高度（像素）")));
  pixelsX.setMaxLength(4);pixelsY.setMaxLength(4);
  pixelsX.setValue(Integer.toString(panel.displaySize.width()));pixelsY.setValue(Integer.toString(panel.displaySize.height()));
  addRenderableWidget(Button.builder(Component.literal("应用"),b->{
   try{var size=new DisplaySize(Integer.parseInt(pixelsX.getValue()),Integer.parseInt(pixelsY.getValue()));
    if(panel.closed){message="窗口已关闭";return;}panel.displaySize=size;VddPrototype.resized(panel);SpatialDesk.INSTANCE.changed();onClose();
   }catch(IllegalArgumentException e){message="请输入宽度 640–3840，高度 480–2160";}
  }).bounds(x,y+44,120,20).build());
  addRenderableWidget(Button.builder(Component.literal("返回"),b->onClose()).bounds(x+140,y+44,120,20).build());
  addRenderableWidget(Button.builder(Component.literal("打开内置驱动安装包"),b->{try{DriverBundle.open();message="安装前请阅读文件夹中的安装说明";}catch(Exception e){message=e.getMessage();}}).bounds(x,y+74,260,20).build());
  addRenderableWidget(Button.builder(Component.literal("重新连接驱动"),b->{VddPrototype.retryConnection();message="正在重新连接驱动";}).bounds(x,y+102,260,20).build());
 }
 @Override public boolean isPauseScreen(){return false;}
 @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float d){}
 @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float d){
  int left=width/2-150,top=height/2-105;GlassPaint.pill(g,left,top,300,235,22,false);
  g.centeredText(font,"独立显示器 · 60 Hz",width/2,top+15,0xfff1f7ff);
  g.text(font,"宽度（像素）",left+20,top+49,0xffd9e2e9,false);
  g.text(font,"高度（像素）",left+165,top+49,0xffd9e2e9,false);
  g.centeredText(font,"修改尺寸会重建此屏，其他窗口继续显示",width/2,top+95,0xffa5bfd4);
  String status=message.isEmpty()?VddPrototype.driverStatus:message;
  g.centeredText(font,font.plainSubstrByWidth(status,280),width/2,top+205,0xffd9e2e9);
  super.extractRenderState(g,x,y,d);
 }
 @Override public void onClose(){Minecraft.getInstance().gui.setScreen(new LauncherScreen(true));}
}
