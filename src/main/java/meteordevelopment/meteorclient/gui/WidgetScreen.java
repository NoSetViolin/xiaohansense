/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.renderer.GuiDebugRenderer;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.renderer.UiThemeReveal;
import meteordevelopment.meteorclient.gui.themes.meteor.MeteorGuiTheme;
import meteordevelopment.meteorclient.gui.themes.meteor.ModernWidgetStyle;
import meteordevelopment.meteorclient.gui.themes.meteor.NeverloseUi;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.utils.Cell;
import meteordevelopment.meteorclient.gui.widgets.WRoot;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.apache.commons.lang3.SystemUtils;
import org.jspecify.annotations.NonNull;
import org.lwjgl.sdl.SDLMouse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static meteordevelopment.meteorclient.MeteorClient.mc;
import static meteordevelopment.meteorclient.utils.Utils.getWindowHeight;
import static meteordevelopment.meteorclient.utils.Utils.getWindowWidth;

public abstract class WidgetScreen extends Screen {
    private static final GuiRenderer RENDERER = new GuiRenderer();
    private static final GuiDebugRenderer DEBUG_RENDERER = new GuiDebugRenderer();
    private static WidgetScreen hiddenMenu;

    public Runnable taskAfterRender;
    protected Runnable enterAction;

    public Screen parent;
    private final WContainer root;
    private WWidget popup;

    /** Dropdowns can cover controls outside their scrolled parent. Route input to the top layer only. */
    public void setPopup(WWidget popup) {
        this.popup = popup;
        if (popup != null) root.mouseMoved(-10000, -10000, lastMouseX, lastMouseY);
        else root.mouseMoved(lastMouseX, lastMouseY, lastMouseX, lastMouseY);
    }

    public boolean hasPopup() {
        return popup != null;
    }

    private WWidget inputRoot() {
        return popup == null ? root : popup;
    }

    protected final GuiTheme theme;

    public boolean locked, lockedAllowClose;
    private boolean closed;
    private boolean onClose;
    private boolean debug;

    private boolean closing, hiding;
    private final UiThemeReveal themeReveal = new UiThemeReveal();

    private double lastMouseX, lastMouseY;

    public double animProgress;
    private double stackOpacity = 1;

    private List<Runnable> onClosed;

    protected boolean firstInit = true;

    public GuiTheme getTheme() {
        return theme;
    }

    public WidgetScreen menuRoot() {
        WidgetScreen root = this;
        while (root.parent instanceof WidgetScreen previous) root = previous;
        return root;
    }

    public void toggleHide() {
        closing = false;
        hiding = !hiding;
        if (hiding) {
            loopWidgets(root, WWidget::onMenuHidden);
            if (popup != null) popup.onMenuHidden();
        }
    }

    public static boolean restoreMenu() {
        WidgetScreen screen = hiddenMenu;
        hiddenMenu = null;
        if (screen == null || screen.menuRoot().parent != mc.gui.screen() || screen.theme != GuiThemes.get()) return false;

        screen.hiding = false;
        mc.gui.setScreen(screen);
        if (mc.gui.screen() != screen) hiddenMenu = screen;
        return true;
    }

    public static void forgetHiddenMenu() {
        hiddenMenu = null;
    }

    public WidgetScreen(GuiTheme theme, String title) {
        super(Component.literal(title));

        this.parent = mc.gui.screen();
        this.root = new WFullScreenRoot();
        this.theme = theme;

        root.theme = theme;

        if (parent != null) {
            animProgress = 1;

            if (this instanceof TabScreen && parent instanceof TabScreen) {
                parent = ((TabScreen) parent).parent;
            }
        }
    }

    public <W extends WWidget> Cell<W> add(W widget) {
        return root.add(widget);
    }

    public void clear() {
        root.clear();
    }

    public void invalidate() {
        root.invalidate();
    }

    public void toggleTheme(WWidget button) {
        toggleTheme(button.parent, button.x + button.width / 2, button.y + button.height / 2);
    }

    public void toggleTheme(WWidget panel, double x, double y) {
        if (theme instanceof MeteorGuiTheme meteorTheme) themeReveal.request(meteorTheme, panel, x, y);
    }

    @Override
    protected void init() {
        MeteorClient.EVENT_BUS.subscribe(this);

        closed = false;

        if (firstInit) {
            firstInit = false;
            initWidgets();
        }

        if (this instanceof meteordevelopment.meteorclient.gui.screens.ModulesScreen
            || this instanceof meteordevelopment.meteorclient.gui.screens.ModuleScreen) root.invalidate();

        mc.textInputManager().startTextInput(this);
    }

    public abstract void initWidgets();

    public void reload() {
        clear();
        initWidgets();
    }

    public void onClosed(Runnable action) {
        if (onClosed == null) onClosed = new ArrayList<>(2);
        onClosed.add(action);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent click, boolean doubled) {
        if (locked || hiding) return false;

        double mouseX = click.x();
        double mouseY = click.y();
        double s = mc.getWindow().getGuiScale();

        mouseX *= s;
        mouseY *= s;

        inputRoot().mouseMoved(mouseX, mouseY, lastMouseX, lastMouseY);
        lastMouseX = mouseX;
        lastMouseY = mouseY;

        // Unfocus all text boxes that are not under the mouse cursor
        loopWidgets(root, widget -> {
            if (widget instanceof WTextBox textBox && textBox.isFocused() && !textBox.mouseOver) {
                textBox.setFocused(false);
            }
        });

        return inputRoot().mouseClicked(new MouseButtonEvent(mouseX, mouseY, click.buttonInfo()), doubled);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent click) {
        if (locked) return false;

        double mouseX = click.x();
        double mouseY = click.y();
        double s = mc.getWindow().getGuiScale();

        mouseX *= s;
        mouseY *= s;

        if (debug && click.button() == MOUSE_BUTTON_RIGHT)
            DEBUG_RENDERER.mouseReleased(root, new MouseButtonEvent(mouseX, mouseY, click.buttonInfo()), 0);

        return inputRoot().mouseReleased(new MouseButtonEvent(mouseX, mouseY, click.buttonInfo()));
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (locked) return;

        double s = mc.getWindow().getGuiScale();
        mouseX *= s;
        mouseY *= s;

        inputRoot().mouseMoved(mouseX, mouseY, lastMouseX, lastMouseY);

        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (locked) return false;

        if (popup != null) {
            double scale = mc.getWindow().getGuiScale();
            popup.mouseMoved(mouseX * scale, mouseY * scale, lastMouseX, lastMouseY);
            popup.mouseScrolled(verticalAmount);
            return true;
        }
        root.mouseScrolled(verticalAmount);

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyReleased(@NonNull KeyEvent event) {
        if (locked) return false;

        if (popup != null) return true;

        boolean ctrl = SystemUtils.IS_OS_MAC
            ? Input.modsMatch(event.modifiers(), MOD_SUPER)
            : Input.modsMatch(event.modifiers(), MOD_CONTROL);

        if (ctrl && event.key() == KEY_9) {
            debug = !debug;
            return true;
        }

        if ((event.key() == KEY_RETURN || event.key() == KEY_NUMPADENTER) && enterAction != null) {
            enterAction.run();
            return true;
        }

        return super.keyReleased(event);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent input) {
        if (locked) return false;

        if (popup != null) return popup.keyPressed(input);

        boolean shouldReturn = root.keyPressed(input) || super.keyPressed(input);
        if (shouldReturn) return true;

        // Select next text box if TAB was pressed
        if (input.key() == KEY_TAB) {
            AtomicReference<WTextBox> firstTextBox = new AtomicReference<>(null);
            AtomicBoolean done = new AtomicBoolean(false);
            AtomicBoolean foundFocused = new AtomicBoolean(false);

            loopWidgets(root, wWidget -> {
                if (done.get() || !(wWidget instanceof WTextBox textBox)) return;

                if (foundFocused.get()) {
                    textBox.setFocused(true);
                    textBox.setCursorMax();

                    done.set(true);
                } else {
                    if (textBox.isFocused()) {
                        textBox.setFocused(false);
                        foundFocused.set(true);
                    }
                }

                if (firstTextBox.get() == null) firstTextBox.set(textBox);
            });

            if (!done.get() && firstTextBox.get() != null) {
                firstTextBox.get().setFocused(true);
                firstTextBox.get().setCursorMax();
            }

            return true;
        }

        boolean ctrl = SystemUtils.IS_OS_MAC
            ? Input.modsMatch(input.modifiers(), MOD_SUPER)
            : Input.modsMatch(input.modifiers(), MOD_CONTROL);

        return (ctrl && input.key() == KEY_C && toClipboard())
            || (ctrl && input.key() == KEY_V && fromClipboard());
    }

    public void keyRepeated(KeyEvent input) {
        if (locked) return;

        inputRoot().keyRepeated(input);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent input) {
        if (locked) return false;

        return inputRoot().charTyped(input);
    }

    @Override
    public void extractBackground(@NonNull GuiGraphicsExtractor graphics) {
        if (this.minecraft.level == null) {
            this.extractPanorama(graphics);
        }
    }

    public void renderCustom(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int s = mc.getWindow().getGuiScale();
        mouseX *= s;
        mouseY *= s;

        boolean overlay = rendersParent();
        boolean animate = !ModernWidgetStyle.isModernScreen() || !(theme instanceof MeteorGuiTheme modern) || modern.uiAnimations.get();
        double step = animate ? Math.max(0, delta / 20 * 14) : 1;
        boolean returning = closing && parent != null && !overlay;
        // Dismissing a modal keeps the parent visible. Hiding the menu fades the entire stack.
        if (overlay) stackOpacity = Math.clamp(stackOpacity + (hiding ? -step : step), 0, 1);
        if (returning) animProgress = 1;
        else if (overlay && !closing) {
            if (!hiding) animProgress = NeverloseUi.animate(theme, animProgress, 1, delta / 20);
        } else {
            animProgress = Math.clamp(animProgress + (closing || hiding ? -step : step), 0, 1);
        }

        RENDERER.theme = theme;
        try (var stack = RENDERER.fade(0, 0, getWindowWidth(), getWindowHeight(), stackOpacity)) {
            if (overlay && parent instanceof WidgetScreen screen) {
                screen.mouseMoved(-10000, -10000);
                screen.renderCustom(graphics, -10000, -10000, delta);
            }
            renderWidgets(graphics, mouseX, mouseY, delta);
        }
        Utils.scaledProjection();
        // The last frame still needs the current screen's materials, font and widget style.
        if (closing && (animProgress == 0 || returning)) closeInternal();
        runAfterRenderTasks();

        if (hiding && (overlay ? stackOpacity : animProgress) == 0 && mc.gui.screen() == this) {
            hiddenMenu = this;
            mc.gui.setScreen(menuRoot().parent);
            if (mc.gui.screen() == this) {
                hiddenMenu = null;
                hiding = false;
            }
        }
    }

    private void renderWidgets(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        GuiKeyEvents.canUseKeys = true;

        // Apply projection without scaling
        Utils.unscaledProjection();

        onRenderBefore(graphics, mouseX, mouseY, delta);

        RENDERER.theme = theme;
        theme.beforeRender();

        theme.textRenderer().setAlpha(RENDERER.getAlpha());
        boolean tooltip;
        try (var ignored = RENDERER.fade(0, 0, getWindowWidth(), getWindowHeight(), animProgress)) {
            RENDERER.begin(graphics, captureBackdrop());
            if (popup == null) root.render(RENDERER, mouseX, mouseY, delta / 20);
            else {
                root.render(RENDERER, -10000, -10000, delta / 20);
                RENDERER.absolutePost(() -> popup.render(RENDERER, mouseX, mouseY, delta / 20));
            }
            RENDERER.end();

            if (theme instanceof MeteorGuiTheme meteorTheme) themeReveal.render(meteorTheme, delta / 20, RENDERER.getAlpha());
            if (themeReveal.isActive()) RENDERER.tooltip = null;
            tooltip = !themeReveal.isActive() && RENDERER.renderTooltip(graphics, mouseX, mouseY, delta / 20);
        }

        if (debug) {
            DEBUG_RENDERER.render(root);
            if (tooltip) DEBUG_RENDERER.render(RENDERER.tooltipWidget);
        }
    }

    protected void runAfterRenderTasks() {
        if (taskAfterRender != null) {
            taskAfterRender.run();
            taskAfterRender = null;
        }
    }

    protected void onRenderBefore(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    /** A modal can fade out over its live parent and reuse the parent's scene blur. */
    protected boolean rendersParent() {
        return false;
    }

    protected boolean captureBackdrop() {
        return !rendersParent();
    }

    @Override
    public void resize(int width, int height) {
        themeReveal.close();
        super.resize(width, height);
        root.invalidate();
    }

    @Override
    public void onClose() {
        if (!hiding && (!locked || lockedAllowClose)) {
            closing = true;
        }
    }

    @Override
    public void removed() {
        themeReveal.close();
        if (!closed || lockedAllowClose) {
            closed = true;
            // Hiding keeps the whole widget tree alive, including uncommitted edits and selection.
            boolean suspended = hiddenMenu == this;
            if (!suspended) onClosed();

            Input.setCursorStyle(CursorTypes.ARROW);

            if (!suspended) {
                loopWidgets(root, widget -> {
                    if (widget instanceof WTextBox textBox && textBox.isFocused()) textBox.setFocused(false);
                });
            }

            MeteorClient.EVENT_BUS.unsubscribe(this);
            GuiKeyEvents.canUseKeys = true;

            if (!suspended && onClosed != null) {
                for (Runnable action : onClosed) action.run();
            }

            if (onClose) {
                double restoreX = mc.mouseHandler.getScaledXPos(mc.getWindow()) * mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
                double restoreY = mc.mouseHandler.getScaledYPos(mc.getWindow()) * mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight();

                taskAfterRender = () -> {
                    locked = true;
                    mc.gui.setScreen(parent);

                    // Restore mouse position to where it was when the screen was closed
                    if (parent != null) {
                        SDLMouse.SDL_WarpMouseInWindow(mc.getWindow().handle(), (float) restoreX, (float) restoreY);
                    }

                    mc.textInputManager().stopTextInput(this);
                };
            }
        }
    }

    private void closeInternal() {
        boolean preOnClose = onClose;
        onClose = true;

        super.onClose();
        removed();

        onClose = preOnClose;
    }

    private void loopWidgets(WWidget widget, Consumer<WWidget> action) {
        action.accept(widget);

        if (widget instanceof WContainer wContainer) {
            for (Cell<?> cell : wContainer.cells) loopWidgets(cell.widget(), action);
        }
    }

    protected void onClosed() {
    }

    public boolean toClipboard() {
        return false;
    }

    public boolean fromClipboard() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !locked || lockedAllowClose;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static class WFullScreenRoot extends WContainer implements WRoot {
        private boolean valid;

        @Override
        public void invalidate() {
            valid = false;
        }

        @Override
        protected void onCalculateSize() {
            width = getWindowWidth();
            height = getWindowHeight();
        }

        @Override
        protected void onCalculateWidgetPositions() {
            for (Cell<?> cell : cells) {
                cell.x = 0;
                cell.y = 0;

                cell.width = width;
                cell.height = height;

                cell.alignWidget();
            }
        }

        @Override
        public boolean render(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            if (!valid) {
                calculateSize();
                calculateWidgetPositions();

                valid = true;
                mouseMoved(mc.mouseHandler.getScaledXPos(mc.getWindow()) * mc.getWindow().getGuiScale(), mc.mouseHandler.getScaledYPos(mc.getWindow()) * mc.getWindow().getGuiScale(), mc.mouseHandler.getScaledXPos(mc.getWindow()) * mc.getWindow().getGuiScale(), mc.mouseHandler.getScaledYPos(mc.getWindow()) * mc.getWindow().getGuiScale());
            }

            return super.render(renderer, mouseX, mouseY, delta);
        }
    }
}
