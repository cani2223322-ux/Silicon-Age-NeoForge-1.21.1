package com.sc.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.sc.SiliconAgeMod;
import com.sc.manual.BookRegistrySC;
import com.sc.manual.BookRegistrySC.BookArticle;
import com.sc.manual.BookRegistrySC.BookChapter;
import com.sc.manual.HandbookAndCommandsSC;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.util.Lazy;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public class GuiBookSC extends Screen {
    public static final Lazy<KeyMapping> KEY_BOOK = Lazy.of(() ->
            new KeyMapping("key.sc.book", InputConstants.Type.KEYSYM,
                    GLFW.GLFW_KEY_G, "key.categories.sc"));

    private static final int W = 280, H = 196;
    private static final int BG = 0xF007131A, CYAN = 0xFF28B8C8;
    private static final int TEXT = 0xFFD8F8FF;
    private static final Set<String> BOOKMARKS = new LinkedHashSet<>();

    private record Page(BookChapter chapter, BookArticle article, String query, int scroll) {}
    private record Icon(int x, int y, ItemStack stack, ResourceLocation id) {}

    private final Deque<Page> history = new ArrayDeque<>();
    private final List<Icon> icons = new ArrayList<>();
    private final List<Component> recipes = new ArrayList<>();
    @Nullable private final Screen parentScreen;
    @Nullable private BookChapter currentChapter;
    @Nullable private BookArticle currentArticle;
    private EditBox searchBox;
    private int left, top, scroll, maxScroll;
    private String query = "";
    private boolean updatingSearch;

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY_BOOK.get());
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        HandbookAndCommandsSC.clientOpenManualHook = stack ->
                Minecraft.getInstance().setScreen(new GuiBookSC(stack.isEmpty()
                        ? null : BookRegistrySC.articleFor(stack), null));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY_BOOK.get().consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                mc.setScreen(new GuiBookSC(
                        BookRegistrySC.articleFor(mc.player.getMainHandItem()), null));
            }
        }
    }

    @SubscribeEvent
    public static void onContainerKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> cs)
                || cs.getFocused() instanceof EditBox
                || !KEY_BOOK.get().isActiveAndMatches(InputConstants.getKey(
                        event.getKeyCode(), event.getScanCode()))) return;
        Slot slot = cs.getSlotUnderMouse();
        if (slot == null || !slot.hasItem()) return;
        ItemStack stack = slot.getItem();
        GuiBookSC book = new GuiBookSC(BookRegistrySC.articleFor(stack), cs);
        if (book.currentArticle == null) book.query = stack.getHoverName().getString();
        event.setCanceled(true);
        Minecraft.getInstance().setScreen(book);
    }

    public GuiBookSC(@Nullable BookArticle initialArticle, @Nullable Screen parentScreen) {
        super(Component.translatable("sc.book.title"));
        this.parentScreen = parentScreen;
        this.currentArticle = initialArticle;
        this.currentChapter = initialArticle == null ? null : initialArticle.chapter();
    }

    public GuiBookSC(@Nullable BookArticle initialArticle) {
        this(initialArticle, null);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        searchBox = new EditBox(font, left + 141, top + 6, 133, 16,
                Component.translatable("sc.book.search"));
        searchBox.setMaxLength(128);
        searchBox.setHint(Component.translatable("sc.book.search"));
        updatingSearch = true;
        searchBox.setValue(query);
        updatingSearch = false;
        searchBox.setResponder(s -> {
            if (updatingSearch) return;
            query = s;
            scroll = 0;
            rebuild();
            setFocused(searchBox);
        });
        rebuild();
    }

    private Button button(int x, int y, int w, int h, Component text, Runnable action) {
        String full = text.getString();
        boolean clipped = font.width(full) > w - 6;
        Component shown = clipped ? Component.literal(
                font.plainSubstrByWidth(full, w - 13) + "…") : text;
        Button b = addRenderableWidget(Button.builder(shown, b0 -> action.run())
                .bounds(left + x, top + y, w, h).build());
        if (clipped) b.setTooltip(Tooltip.create(text));
        return b;
    }

    private void navigate(@Nullable BookChapter chapter, @Nullable BookArticle article) {
        history.push(new Page(currentChapter, currentArticle, query, scroll));
        currentChapter = chapter;
        currentArticle = article;
        query = "";
        scroll = 0;
        syncSearchAndRebuild();
    }

    private void open(BookArticle article) {
        if (article != null) navigate(article.chapter(), article);
    }

    private void back() {
        if (history.isEmpty()) {
            onClose();
            return;
        }
        Page p = history.pop();
        currentChapter = p.chapter();
        currentArticle = p.article();
        query = p.query();
        scroll = p.scroll();
        syncSearchAndRebuild();
    }

    private void syncSearchAndRebuild() {
        if (searchBox != null) {
            updatingSearch = true;
            searchBox.setValue(query);
            updatingSearch = false;
        }
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        icons.clear();
        recipes.clear();
        maxScroll = 0;
        button(5, 5, 54, 18, Component.translatable("sc.book.home"),
                () -> navigate(null, null));
        button(61, 5, 54, 18, Component.translatable("sc.book.back"), this::back);
        boolean marked = currentArticle != null && BOOKMARKS.contains(currentArticle.key());
        button(117, 5, 20, 18, Component.literal(marked ? "★" : "☆"), () -> {
            if (currentArticle == null) return;
            String key = currentArticle.key();
            if (!BOOKMARKS.remove(key)) BOOKMARKS.add(key);
            rebuild();
        }).active = currentArticle != null && query.length() < 2;
        addRenderableWidget(searchBox);
        if (query.length() >= 2) {
            articleList(new ArrayList<>(BookRegistrySC.search(query)), 270);
        } else if (currentChapter == null && currentArticle == null) {
            int i = 0;
            for (BookChapter ch : BookChapter.values()) {
                button(5 + i % 3 * 91, 30 + i / 3 * 26, 88, 23,
                        Component.translatable(ch.titleKey()), () -> {
                            var list = BookRegistrySC.articlesIn(ch);
                            navigate(ch, list.isEmpty() ? null : list.getFirst());
                        }).setTooltip(Tooltip.create(Component.translatable(ch.descKey())));
                i++;
            }
            List<String> keys = new ArrayList<>(BOOKMARKS);
            maxScroll = Math.max(0, keys.size() - 3);
            scroll = Math.min(scroll, maxScroll);
            for (i = 0; i < 3 && i + scroll < keys.size(); i++) {
                BookArticle a = BookRegistrySC.articleByKey(keys.get(i + scroll));
                if (a != null) {
                    button(5 + i * 91, 169, 88, 20,
                            Component.literal("★ ").append(a.title()), () -> open(a));
                }
            }
        } else {
            articleList(new ArrayList<>(BookRegistrySC.articlesIn(currentChapter)), 96);
            if (currentArticle != null) prepareArticle();
        }
    }

    private void articleList(List<BookArticle> list, int w) {
        maxScroll = Math.max(0, list.size() - 8);
        scroll = Math.min(scroll, maxScroll);
        for (int i = 0; i < 8 && i + scroll < list.size(); i++) {
            BookArticle a = list.get(i + scroll);
            button(4, 29 + i * 20, w, 18, a.title(), () -> open(a));
        }
    }

    private void prepareArticle() {
        for (ResourceLocation id : currentArticle.contentIds()) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            if (stack.isEmpty()) continue;
            icons.add(new Icon(left + 105 + icons.size() * 19, top + 139, stack, id));
            if (minecraft != null && minecraft.level != null && recipes.size() < 2) {
                for (RecipeHolder<?> h : BookRegistrySC.recipesFor(minecraft.level.getRecipeManager(),
                        minecraft.level.registryAccess(), stack)) {
                    recipes.add(Component.literal(h.id().getPath()));
                    if (recipes.size() == 2) break;
                }
            }
            if (icons.size() == 9) break;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        g.fill(left, top, left + W, top + H, BG);
        g.renderOutline(left, top, W, H, CYAN);
        g.hLine(left + 3, left + W - 4, top + 25, CYAN);
        if (query.length() < 2 && currentChapter == null) {
            g.hLine(left + 5, left + 274, top + 163, CYAN);
        }
        if (query.length() < 2 && currentArticle != null) {
            int x = left + 104, y = top + 31;
            g.vLine(left + 101, top + 27, top + 191, CYAN);
            g.drawString(font, font.plainSubstrByWidth(currentArticle.title().getString(), 172),
                    x, y, CYAN, false);
            Component summary = currentArticle.summary();
            g.enableScissor(x, y + 13, x + 172, top + 136);
            g.drawWordWrap(font, summary, x, y + 13, 172, TEXT);
            g.disableScissor();
            int ry = y + 16 + font.split(summary, 172).size() * font.lineHeight;
            ResourceLocation tex = currentArticle.diagramTexture();
            if (tex != null && ry + 40 <= top + 136) {
                g.blit(tex, x + 54, ry, 0, 0, 64, 40, 64, 40);
            }
            for (Icon icon : icons) g.renderItem(icon.stack(), icon.x(), icon.y());
            for (int i = 0; i < recipes.size(); i++) {
                g.drawString(font, font.plainSubstrByWidth("⚒ " + recipes.get(i).getString(), 172),
                        x, top + 162 + i * 12, TEXT, false);
            }
        }
        for (var r : this.renderables) {
            r.render(g, mx, my, delta);
        }
        for (Icon icon : icons) {
            if (hover(icon, mx, my)) g.renderTooltip(font, icon.stack(), mx, my);
        }
    }

    private boolean hover(Icon i, double x, double y) {
        return x >= i.x() && x < i.x() + 16 && y >= i.y() && y < i.y() + 16;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && (searchBox == null || !searchBox.isFocused())) {
            back();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) {
            for (Icon i : icons) {
                if (hover(i, x, y)) {
                    open(BookRegistrySC.articleFor(i.id()));
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (maxScroll == 0 || dy == 0) return super.mouseScrolled(x, y, dx, dy);
        scroll = Math.max(0, Math.min(maxScroll, scroll + (dy > 0 ? -1 : 1)));
        rebuild();
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (parentScreen instanceof AbstractContainerScreen<?> cs
                && (mc.player == null || mc.player.containerMenu != cs.getMenu())) {
            mc.setScreen(null);
            return;
        }
        mc.setScreen(parentScreen);
    }
}
