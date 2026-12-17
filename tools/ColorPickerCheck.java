/*
 * UI regression fixture for xiaohansense. Not included in the client artifact.
 */
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.gui.*;
import meteordevelopment.meteorclient.gui.screens.*;
import meteordevelopment.meteorclient.gui.screens.settings.ColorSettingScreen;
import meteordevelopment.meteorclient.gui.themes.meteor.*;
import meteordevelopment.meteorclient.gui.widgets.*;
import meteordevelopment.meteorclient.gui.widgets.containers.*;
import meteordevelopment.meteorclient.gui.widgets.input.*;
import meteordevelopment.meteorclient.gui.widgets.pressable.*;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.NightMode;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

public class ColorPickerCheck implements ClientModInitializer {
    private int stage, ticks, total, checks;
    private MeteorGuiTheme theme;
    private NightMode module;
    private ModuleScreen parent;
    private ColorSettingScreen picker;
    private String originalClipboard;
    private boolean previousFavorite;
    private final List<String> results = new ArrayList<>();

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try { tick(mc); } catch(Throwable error) {
                error.printStackTrace();
                if(originalClipboard != null) mc.keyboardHandler.setClipboard(originalClipboard);
                try { Files.writeString(Path.of("color-picker.failed"),error.toString()); } catch(Exception ignored) {}
                mc.stop();
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        if(++total>2200)throw new AssertionError("UI test timed out at stage "+stage);
        if(mc.gui.overlay()!=null || GuiThemes.get()==null || mc.gui.screen()==null)return;
        mc.getFramerateLimitTracker().onInputReceived();
        ticks++;
        if(ticks<25)return;
        ticks=0;
        switch(stage++) {
            case 0 -> {
                originalClipboard=mc.keyboardHandler.getClipboard();
                theme=(MeteorGuiTheme)GuiThemes.get();
                theme.modernLightMode.set(false);theme.uiSize.set(MeteorGuiTheme.UiSize.Default);
                module=Modules.get().get(NightMode.class);
                module.mode.set(NightMode.Mode.Aurora);
                mc.gui.setScreen(new ModulesScreen(theme));
                parent=new ModuleScreen(theme,module);mc.gui.setScreen(parent);
                checkScrollRegression();
            }
            case 1 -> {
                var tabs=(WWidget)field(field(parent,"panel"),"tabs");
                for(var tab:(List<?>)field(tabs,"tabs")){
                    if(!"Aurora Sky".equals(field(tab,"name")))continue;
                    double x=tabs.x+(double)field(tab,"left")+(double)field(tab,"width")/2;
                    click(parent,x,tabs.y+tabs.height/2);
                    release(parent,x,tabs.y+tabs.height/2);
                    check(field(parent,"selectedGroup")==field(tab,"group"),"color group selected through the visible tab");
                    break;
                }
            }
            case 2 -> { screenshot("details");openViaSetting(module.skyColor); }
            case 3 -> {
                check(picker.parent==parent,"picker retains the module details instance");
                check(ModernWidgetStyle.isModernScreen(),"picker inherits modern theme and scale");
                checkBounds();screenshot("picker-dark");
                var hex=(WTextBox)field(picker,"hex");
                hex.set("#12A4DD80");hex.action.run();
                check(module.skyColor.get().r==18&&module.skyColor.get().g==164&&module.skyColor.get().a==128,"HEX updates RGBA");
                hex.set("#oops");hex.action.run();
                check(module.skyColor.get().r==18,"invalid HEX leaves the color unchanged");
                picker.toClipboard();module.skyColor.set(new SettingColor(0,0,0));
                check(picker.fromClipboard()&&module.skyColor.get().g==164,"color clipboard round trip");
                mc.keyboardHandler.setClipboard(originalClipboard);
                var sv=(WWidget)field(picker,"brightnessQuad");
                click(picker,sv.x+sv.width*.6,sv.y+sv.height*.4);
                picker.mouseMoved((sv.x+sv.width*2)/mc.getWindow().getGuiScale(),(sv.y-100)/mc.getWindow().getGuiScale());
                release(picker,sv.x+sv.width*2,sv.y-100);
                check(module.skyColor.get().a==128,"HSV drag preserves alpha");
                check(module.skyColor.get().r!=18||module.skyColor.get().g!=164||module.skyColor.get().b!=221,
                    "HSV pointer drag actually changes the color");
                check(module.skyColor.get().r>=0&&module.skyColor.get().r<=255,"dragging beyond picker clamps channels");
                theme.modernLightMode.set(true);theme.applyModernPalette();
            }
            case 4 -> {
                checkBounds();screenshot("picker-light");
                theme.uiSize.set(MeteorGuiTheme.UiSize.Large);
            }
            case 5 -> {
                checkBounds();screenshot("picker-light-125");
                theme.modernLightMode.set(false);theme.applyModernPalette();
                org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(mc.getWindow().handle(),854,480);
            }
            case 6 -> {
                checkBounds();screenshot("picker-small-125");
                previousFavorite=module.favorite;
                WWidget button=(WWidget)field(field(parent,"panel"),"favorite");
                click(picker,button.x+button.width/2,button.y+button.height/2);
                release(picker,button.x+button.width/2,button.y+button.height/2);
            }
            case 7 -> {
                check(mc.gui.screen()==parent,"outside click returns to existing details");
                check(module.favorite==previousFavorite,"outside click does not activate underlying favorite");
                openViaSetting(module.auroraColor);
            }
            case 8 -> {
                checkBounds();screenshot("picker-aurora");
                picker.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE,InputConstants.KEY_ESCAPE,0,false));
            }
            case 9 -> {
                check(mc.gui.screen()==parent,"Escape closes only the palette");
                openViaSetting(module.auroraSecondary);
            }
            case 10 -> {
                var a=(WIntEdit)field(picker,"aItb");a.set(47);a.action.run();
                check(module.auroraSecondary.get().a==47,"alpha field updates setting");
                var rainbow=(WCheckbox)field(picker,"rainbow");rainbow.checked=true;rainbow.action.run();
                check(module.auroraSecondary.get().rainbow,"rainbow toggle persists");
                findButton(root(picker),"Done").action.run();
            }
            case 11 -> {
                check(mc.gui.screen()==parent,"Done returns to details");
                screenshot("details-restored");
                for(int i=0;i<10;i++){
                    openViaSetting(module.skyColor);
                    mc.gui.setScreen(parent);
                }
                check(mc.gui.screen()==parent,"repeated opening and closing is safe");
                theme.uiEffects.set(MeteorGuiTheme.UiEffects.Off);
                theme.uiAnimations.set(false);
                openViaSetting(module.skyColor);
            }
            case 12 -> {
                checkBounds();screenshot("picker-effects-off");
                findButton(root(picker),"×").action.run();
            }
            case 13 -> {
                check(mc.gui.screen()==parent,"close button restores details with effects/animations off");
                Files.writeString(Path.of("color-picker.ok"),String.join("\n",results)+"\nPASS: "+checks+" UI assertions.\n");
                mc.keyboardHandler.setClipboard(originalClipboard);
                mc.stop();
            }
        }
    }

    private void checkScrollRegression() throws Exception {
        var view=theme.view();
        view.scrollOnlyWhenMouseOver=false;
        view.height=100.5;
        set(view,WView.class,"actualHeight",100.25);
        set(view,WView.class,"targetScroll",12d);
        var method=WView.class.getDeclaredMethod("updateScroll",double.class);method.setAccessible(true);
        method.invoke(view,1d/60);
        check((double)field(view,WView.class,"scroll")==0,"fractional negative scroll range is safe");
        view.onMouseScrolled(-1);
        check((double)field(view,WView.class,"targetScroll")==0,"scroll wheel handles a rounded empty range");
    }

    private void openViaSetting(Setting<SettingColor> setting) throws Exception {
        var swatch=findColor(root(parent),setting);
        if(swatch==null)throw new AssertionError("Could not locate setting swatch "+setting.name);
        click(parent,swatch.x+swatch.width/2,swatch.y+swatch.height/2);
        release(parent,swatch.x+swatch.width/2,swatch.y+swatch.height/2);
        picker=(ColorSettingScreen)Minecraft.getInstance().gui.screen();
    }

    private void checkBounds() throws Exception {
        WWidget panel=(WWidget)field(picker,"panel");
        check(panel.x>=0&&panel.y>=0&&panel.x+panel.width<=Minecraft.getInstance().getWindow().getWidth()+1
            &&panel.y+panel.height<=Minecraft.getInstance().getWindow().getHeight()+1,"palette fits the window");
        var hex=(WWidget)field(picker,"hex");
        check(hex.x>=panel.x&&hex.x+hex.width<=panel.x+panel.width,"HEX hit area stays inside palette");
        var view=(WView)field(picker,"content");
        check(Double.isFinite((double)field(view,WView.class,"scroll")),"scroll state remains finite");
    }

    private static WWidget findColor(WWidget node,Setting<SettingColor> color)throws Exception{
        if(node.getClass().getSimpleName().equals("WSwatch")&&field(node,"setting")==color)return node;
        if(node instanceof WContainer c)for(var cell:c.cells){var found=findColor(cell.widget(),color);if(found!=null)return found;}
        return null;
    }
    private static WButton findButton(WWidget node,String label){
        if(node instanceof WButton b&&label.equals(b.getText()))return b;
        if(node instanceof WContainer c)for(var cell:c.cells){var found=findButton(cell.widget(),label);if(found!=null)return found;}
        return null;
    }
    private static WWidget root(WidgetScreen screen)throws Exception{return (WWidget)field(screen,WidgetScreen.class,"root");}
    private static Object field(Object value,String name)throws Exception{return field(value,value.getClass(),name);}
    private static Object field(Object value,Class<?> cls,String name)throws Exception{
        var f=cls.getDeclaredField(name);f.setAccessible(true);return f.get(value);
    }
    private static void set(Object value,Class<?> cls,String name,Object data)throws Exception{
        var f=cls.getDeclaredField(name);f.setAccessible(true);f.set(value,data);
    }
    private static void click(WidgetScreen screen,double x,double y){
        int scale=Minecraft.getInstance().getWindow().getGuiScale();
        screen.mouseClicked(new MouseButtonEvent(x/scale,y/scale,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0)),false);
    }
    private static void release(WidgetScreen screen,double x,double y){
        int scale=Minecraft.getInstance().getWindow().getGuiScale();
        screen.mouseReleased(new MouseButtonEvent(x/scale,y/scale,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0)));
    }
    private void check(boolean success,String message){
        if(!success)throw new AssertionError(message);
        checks++;results.add("PASS: "+message);
    }
    private void screenshot(String name){
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(),image->{
            try(image){image.writeToFile(Path.of(name+".png"));}catch(Exception e){throw new RuntimeException(e);}
        });
    }
}
