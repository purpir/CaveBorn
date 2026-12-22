package ru.purpir.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import ru.purpir.Caveborn;
import ru.purpir.bestiary.Mail;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.MapleBlocks;
import ru.purpir.city.CityGear;
import ru.purpir.client.screen.BestiaryCatalog.Entry;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.entity.ModEntities;
import ru.purpir.item.ModItems;
import ru.purpir.solar.BladeDance;

import java.util.*;

import static ru.purpir.client.screen.BestiaryCatalog.*;

public final class BestiaryScreen extends Screen {
    private static final int W = 524, H = 328, LEFT = 26, RIGHT = 284, PAGE = 214, TOP = 25, END = 296;
    private static final int INK = 0xff3d261f, MUTED = 0xff774a31, RED = 0xff8a2c20, RULE = 0xffc3985e,
        GOLD = 0xffffce64, TEAL = 0xff21514c, PAPER = 0xffffefc5;
    private static final Identifier SPREAD = Identifier.of(Caveborn.MOD_ID, "textures/gui/bestiary_spread.png");
    private static final Identifier DISTRICTS = Identifier.of(Caveborn.MOD_ID, "textures/gui/city_symbols.png");
    private static final List<String> SHORTCUTS = List.of(HOME, RECIPES, SOLAR, MAIL);
    private static final List<String> SETS = List.of("bronze", "alloy", "workwear");
    private static final int COLS = 4, PER_PAGE = COLS * 5;
    private static List<Mail> inbox = List.of();
    private static long pendingRewards;
    private static final SystemToast.Type MAIL_TOAST = new SystemToast.Type(6000);
    private record Row(String chapter, Entry entry) {}
    private record View(String chapter, String tab, String id, Item recipe, boolean usages, int variant,
                        String query, int first, int scroll, int rank) {}
    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final Deque<View> history = new ArrayDeque<>();
    private final List<Row> rows = new ArrayList<>();
    private BestiaryCatalog catalog;
    private BestiaryRecipes recipes;
    private String chapter = HOME, tab = "";
    private Entry selected;
    private Item recipe;
    private boolean usages, inPage, dragging;
    private TextFieldWidget search;
    private int variant, first, scroll, maxScroll, rank, mx, my;
    private float scale, left, top;
    private Text tooltip;
    private ItemStack hovered = ItemStack.EMPTY;
    private LivingEntity portrait;

    public BestiaryScreen() {
        this(null);
    }

    public BestiaryScreen(Screen parent) {
        super(Text.translatable("item.caveborn.bestiary"));
        this.parent = parent;
    }

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> setInbox(List.of()));
        ClientPlayNetworking.registerGlobalReceiver(Mail.Inbox.ID, (payload, context) -> {
            setInbox(payload.letters());
            var client = context.client();
            if (client.currentScreen instanceof BestiaryScreen screen) screen.refresh();
            if (payload.notice() != Mail.Notice.NONE) {
                boolean arrived = payload.notice() == Mail.Notice.ARRIVED;
                Text subject = Text.literal(arrived ? tr("mail.arrived") : tr("chapter.mail"));
                Text message = Text.literal(arrived ? tr("mail." + inbox.getFirst().id() + ".title") : tr("mail.full"));
                client.getToastManager().add(SystemToast.create(client, MAIL_TOAST, subject, message));
            }
        });
    }

    private static void setInbox(List<Mail> letters) {
        inbox = List.copyOf(letters);
        pendingRewards = inbox.stream().filter(Mail::pending).count();
    }

    public static void drawRewardDot(DrawContext g, int x, int y) {
        if (pendingRewards == 0) return;
        int red = 0xffff3030;
        g.fill(x + 1, y, x + 4, y + 5, red);
        g.fill(x, y + 1, x + 5, y + 4, red);
    }

    @Override protected void init() {
        scale = Math.min(1f, Math.min((width - 6f) / (W + 46), (height - 6f) / H));
        left = Math.round((width - W * scale) / 2);
        top = Math.round((height - H * scale) / 2);
        String old = search == null ? "" : search.getText();
        search = addDrawableChild(new TextFieldWidget(textRenderer, 0, 0, PAGE - 42, 12, Text.literal(tr("search"))));
        search.setDrawsBackground(false);
        search.setTextShadow(false);
        search.setMaxLength(64);
        search.setEditableColor(INK);
        search.setText(old);
        search.setChangedListener(value -> {
            first = 0;
            filter();
            if (!chapter.equals(HOME)) select(rows.isEmpty() ? null : rows.getFirst().entry);
        });
        recipes = new BestiaryRecipes(client.world);
        refresh();
    }

    private void refresh() {
        catalog = new BestiaryCatalog(recipes, inbox);
        filter();
        if (!chapter.equals(HOME)) {
            selected = lookup(selected == null ? "" : selected.id());
            if (selected == null && !rows.isEmpty()) select(rows.getFirst().entry);
        }
    }

    private Entry lookup(String id) {
        for (var entry : catalog.chapters.get(chapter)) if (entry.id().equals(id)) return entry;
        return null;
    }

    private boolean grid() {
        return chapter.equals(RECIPES) || chapter.equals("items") || chapter.equals("blocks")
            || chapter.equals(SOLAR) && (tab.equals("powers") || tab.equals("sets")) && search.getText().isBlank();
    }

    private boolean armorSets() {
        return chapter.equals("armor") && search.getText().isBlank();
    }

    private int capacity() {
        if (grid()) return PER_PAGE;
        if (chapter.equals(HOME) || chapter.equals("dungeons")) return 10;
        return catalog.tabs.containsKey(chapter) ? 8 : 9;
    }

    private void filter() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        rows.clear();
        if (chapter.equals(HOME)) {
            if (!query.isEmpty()) catalog.chapters.forEach((key, entries) -> matches(key, entries, query));
        } else matches(chapter, catalog.chapters.get(chapter), query);
        first = Math.clamp(first, 0, Math.max(0, rows.size() - 1)) / capacity() * capacity();
    }

    private void matches(String key, List<Entry> entries, String query) {
        for (var e : entries) {
            if (chapter.equals(HOME) && key.equals(RECIPES) && catalog.articles.containsKey(e.icon().getItem())) continue;
            if (query.isEmpty() && !tab.isEmpty() && !tab.equals("all") && !tab.equals(catalog.group(key, e))) continue;
            if (query.isEmpty() || e.title().toLowerCase(Locale.ROOT).contains(query) || e.id().contains(query)
                    || e.searchAlias().toLowerCase(Locale.ROOT).contains(query)
                    || Registries.ITEM.getId(e.icon().getItem()).getPath().contains(query) && catalog.powers.get(e.icon().getItem()) == e) {
                rows.add(new Row(key, e));
            }
        }
    }

    private void remember() {
        if (history.size() >= 64) history.removeLast();
        history.push(new View(chapter, tab, selected == null ? "" : selected.id(), recipe, usages, variant,
            search.getText(), first, scroll, rank));
    }

    private void flip() {
        client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ITEM_BOOK_PAGE_TURN, 1f, .55f));
    }

    private void back() {
        setFocused(null);
        if (history.isEmpty()) {
            goHome();
            return;
        }
        flip();
        var old = history.pop();
        chapter = old.chapter;
        tab = old.tab;
        search.setText(old.query);
        first = old.first;
        filter();
        selected = lookup(old.id);
        recipe = old.recipe;
        usages = old.usages;
        variant = old.variant;
        scroll = old.scroll;
        rank = old.rank;
    }

    private void goHome() {
        history.clear();
        open(HOME, null, false);
    }

    private void open(String section, Entry entry, boolean push) {
        if (push) remember();
        flip();
        chapter = section;
        var tabs = catalog.tabs.get(section);
        tab = tabs == null ? "" : entry == null ? tabs.getFirst() : catalog.group(section, entry);
        showGroup(entry);
    }

    private void showGroup(Entry entry) {
        setFocused(null);
        search.setText("");
        first = 0;
        filter();
        if (entry != null) {
            int index = rows.indexOf(new Row(chapter, entry));
            if (index >= 0) first = index / capacity() * capacity();
        }
        select(entry == null && !rows.isEmpty() ? rows.getFirst().entry : entry);
    }

    private void select(Entry entry) {
        selected = entry;
        scroll = variant = rank = 0;
        usages = false;
        recipe = chapter.equals(RECIPES) && entry != null ? entry.icon().getItem() : null;
    }

    private void choose(Row row) {
        setFocused(null);
        if (row.chapter.equals(HOME)) open(row.entry.id(), null, true);
        else if (!row.chapter.equals(chapter) || !search.getText().isBlank() && chapter.equals(SOLAR)) {
            open(row.chapter, row.entry, true);
        } else if (chapter.equals(SOLAR) && row.entry.id().equals("infusion")) {
            open(SOLAR, null, true);
        } else select(row.entry);
    }

    private void showRecipe(Item item, boolean uses) {
        if (recipe == item && uses == usages) return;
        remember();
        recipe = item;
        usages = uses;
        scroll = variant = 0;
    }

    private void page(int delta) {
        int next = first + delta * capacity();
        if (next < 0 || next >= rows.size()) return;
        flip();
        first = next;
        if (!chapter.equals(HOME)) select(rows.get(first).entry);
    }

    @Override public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        mx = (int)Math.floor((mouseX - left) / scale);
        my = (int)Math.floor((mouseY - top) / scale);
        tooltip = null;
        hovered = ItemStack.EMPTY;
        hits.clear();
        g.fill(0, 0, width, height, 0x850e090c);
        var matrices = g.getMatrices();
        matrices.pushMatrix();
        matrices.translate(left, top);
        matrices.scale(scale, scale);
        bookmarks(g);
        g.drawTexture(RenderPipelines.GUI_TEXTURED, SPREAD, 0, 0, 0, 0, W, H, W, H);
        boolean home = chapter.equals(HOME);
        search.setPosition(LEFT + 23, home ? 265 : 54);
        if (home) cover(g);
        else {
            index(g);
            g.enableScissor(RIGHT - 2, TOP - 1, RIGHT + PAGE + 2, END);
            inPage = true;
            int y = TOP - scroll;
            int end = recipe != null ? recipePage(g, y) : articlePage(g, y);
            inPage = false;
            g.disableScissor();
            maxScroll = Math.max(0, end - y - (END - TOP));
            scroll = Math.min(maxScroll, scroll);
            if (maxScroll > 0) scrollbar(g);
        }
        super.render(g, mx, my, delta);
        matrices.popMatrix();
        if (!hovered.isEmpty()) g.drawItemTooltip(textRenderer, hovered, mouseX, mouseY);
        else if (tooltip != null) g.drawTooltip(tooltip, mouseX, mouseY);
    }

    private void bookmarks(DrawContext g) {
        for (int i = 0; i < SHORTCUTS.size(); i++) {
            String id = SHORTCUTS.get(i);
            int y = 44 + i * 41;
            int color = switch (id) {
                case RECIPES -> 0xff8c4a24;
                case SOLAR -> 0xff906826;
                case MAIL -> 0xff913c34;
                default -> TEAL;
            };
            boolean over = hit(W, y, 23, 33, () -> {
                if (id.equals(HOME)) goHome();
                else if (!chapter.equals(id) || recipe != null) open(id, null, true);
            });
            int x = W + (over || chapter.equals(id) ? 4 : 1);
            g.fill(W - 10, y, x + 17, y + 33, INK);
            g.fill(W - 10, y + 3, x + 20, y + 30, INK);
            g.fill(W - 10, y + 2, x + 16, y + 31, color);
            g.fill(x + 16, y + 4, x + 18, y + 29, color);
            g.fill(W - 5, y + 3, x + 16, y + 4, GOLD);
            g.fill(W - 5, y + 29, x + 16, y + 30, RULE);
            Item icon = switch (id) {
                case RECIPES -> Items.CRAFTING_TABLE;
                case SOLAR -> ModItems.SOLAR_CRYSTAL;
                case MAIL -> Items.PAPER;
                default -> ModItems.BESTIARY;
            };
            g.drawItem(new ItemStack(icon), x, y + 8);
            if (id.equals(MAIL)) drawRewardDot(g, x + 11, y + 4);
            if (over) tooltip = Text.literal(tr("chapter." + id));
        }
    }

    private void cover(DrawContext g) {
        int mid = LEFT + PAGE / 2;
        String[] parts = title.getString().split(" ", 2);
        if (parts.length == 2) {
            large(g, parts[0], mid, 34, 2f, INK);
            large(g, parts[1], mid, 60, 1.35f, RED);
        } else large(g, parts[0], mid, 42, 1.6f, INK);
        ornament(g, mid, 82, 72);
        plate(g, AWAKENING, mid - 99, 97, 198, 132);
        searchField(g);
        if (!search.getText().isBlank()) {
            sectionTitle(g, RIGHT, tr("results"));
            list(g, RIGHT, 51, 22);
            pager(g, RIGHT, 276);
            return;
        }
        sectionTitle(g, RIGHT, tr("chapter.home"));
        int i = 0;
        for (var entry : catalog.chapters.get(HOME)) {
            int y = 49 + i * 22;
            boolean over = hit(RIGHT - 2, y, PAGE + 4, 21, () -> open(entry.id(), null, true));
            if (over) g.fill(RIGHT - 2, y, RIGHT + PAGE + 2, y + 21, 0x3fba7731);
            g.drawItem(entry.icon(), RIGHT + 3, y + 2);
            String label = entry.title();
            boolean showRewards = entry.id().equals(MAIL) && pendingRewards > 0;
            if (showRewards) label += "  (" + pendingRewards + ")";
            int labelColor = over || showRewards ? RED : INK;
            g.drawText(textRenderer, label, RIGHT + 26, y + 6, labelColor, false);
            for (int x = RIGHT + 31 + textRenderer.getWidth(label); x < RIGHT + PAGE - 23; x += 4) {
                g.fill(x, y + 12, x + 1, y + 13, RULE);
            }
            String number = over ? "›" : (i < 9 ? "0" : "") + (i + 1);
            center(g, number, RIGHT + PAGE - 10, y + 6, over ? RED : MUTED);
            i++;
        }
    }

    private void searchField(DrawContext g) {
        int x = LEFT, y = search.getY() - 6;
        int line = search.isFocused() ? RED : RULE;
        g.fill(x, y, x + PAGE, y + 20, line);
        g.fill(x + 1, y + 1, x + PAGE - 1, y + 19, 0xfffff2d2);
        g.fill(x + 7, y + 5, x + 14, y + 12, MUTED);
        g.fill(x + 8, y + 6, x + 13, y + 11, PAPER);
        for (int i = 0; i < 4; i++) g.fill(x + 13 + i, y + 11 + i, x + 15 + i, y + 13 + i, MUTED);
        if (!search.getText().isEmpty()) {
            boolean over = hit(x + PAGE - 19, y, 19, 20, () -> search.setText(""));
            center(g, "×", x + PAGE - 9, y + 6, over ? RED : MUTED);
        } else if (!search.isFocused()) {
            g.drawText(textRenderer, tr("search"), search.getX(), search.getY(), MUTED, false);
        }
    }

    private void index(DrawContext g) {
        sectionTitle(g, LEFT, tr("chapter." + chapter));
        arrow(g, LEFT - 1, 21, false, true, this::back);
        searchField(g);
        List<String> tabs = catalog.tabs.getOrDefault(chapter, List.of());
        if (!tabs.isEmpty()) {
            int total = tabs.stream().mapToInt(k -> textRenderer.getWidth(tr("tab." + k))).sum();
            int gap = Math.max(0, (PAGE - total) / tabs.size());
            int x = LEFT + (PAGE - total - tabs.size() * gap) / 2;
            for (String id : tabs) {
                String label = tr("tab." + id);
                int w = textRenderer.getWidth(label) + gap;
                boolean active = tab.equals(id) && search.getText().isBlank();
                boolean over = hit(x, 74, w, 20, () -> {
                    if (active) return;
                    remember();
                    tab = id;
                    showGroup(null);
                });
                if (active) {
                    g.fill(x + 1, 74, x + w - 1, 92, TEAL);
                    g.fill(x + 1, 91, x + w - 1, 93, RULE);
                }
                center(g, label, x + w / 2, 79, active ? PAPER : over ? RED : INK);
                x += w;
            }
        }
        if (chapter.equals(SOLAR) && tab.equals("blade_dance") && search.getText().isBlank()) {
            bladeIndex(g);
            return;
        }
        if (armorSets()) {
            armor(g);
            return;
        }
        if (grid()) {
            int count = Math.min(rows.size() - first, PER_PAGE);
            for (int i = 0; i < count; i++) {
                Row row = rows.get(first + i);
                int x = LEFT + 26 + i % COLS * 43, y = 102 + i / COLS * 34;
                tile(g, row.entry, x, y, () -> choose(row));
            }
            if (chapter.equals(SOLAR) && tab.equals("sets")) {
                int bottom = 102 + ((count + COLS - 1) / COLS) * 34;
                ornament(g, LEFT + PAGE / 2, bottom + 3, 64);
                paragraph(g, tr("sets.rules"), LEFT + 6, bottom + 12, PAGE - 12, TEAL);
            } else if (count <= PER_PAGE - COLS && count > 0) ornament(g, LEFT + PAGE / 2, 267, 42);
        } else list(g, LEFT, tabs.isEmpty() ? 75 : 99, chapter.equals("dungeons") ? 20 : 22);
        pager(g, LEFT, 278);
    }

    private void bladeIndex(DrawContext g) {
        button(g, LEFT + 10, 103, PAGE - 20, tr("blade_dance.overview"), () -> showBlade(0));
        center(g, tr("blade_dance.pick"), LEFT + PAGE / 2, 134, MUTED);
        for (int i = 0; i < BladeDance.MATERIALS.size(); i++) {
            var entry = catalog.powers.get(BladeDance.MATERIALS.get(i).item);
            int index = i + 1;
            int x = LEFT + 26 + i % COLS * 43, y = 151 + i / COLS * 34;
            tile(g, entry, x, y, variant == index, () -> showBlade(index));
        }
        ornament(g, LEFT + PAGE / 2, 261, 42);
        center(g, tr("blade_dance.launch"), LEFT + PAGE / 2, 276, TEAL);
    }

    private void showBlade(int index) {
        if (variant != index) remember();
        variant = index;
        scroll = 0;
    }

    private void armor(DrawContext g) {
        for (int i = 0; i < SETS.size(); i++) {
            var set = SETS.get(i);
            var heading = lookup(set);
            int y = 80 + i * 72;
            boolean over = hit(LEFT, y - 3, PAGE, 18, () -> select(heading));
            center(g, heading.title() + "  ›", LEFT + PAGE / 2, y, over || selected == heading ? RED : INK);
            int x = LEFT + (i == 2 ? 47 : 26);
            for (var row : rows) {
                Item item = row.entry.icon().getItem();
                if (catalog.articles.get(item) != row.entry || !set.equals(catalog.groups.get(item))) continue;
                tile(g, row.entry, x, y + 17, () -> select(row.entry));
                x += 43;
            }
        }
    }

    private void list(DrawContext g, int x, int start, int pitch) {
        int count = Math.min(rows.size() - first, capacity());
        if (count == 0) {
            center(g, tr(chapter.equals(MAIL) && inbox.isEmpty() ? "mail.empty" : "empty"), x + PAGE/2, start + 24, MUTED);
            return;
        }
        for (int i = 0; i < count; i++) {
            var row = rows.get(first + i);
            Entry e = row.entry;
            int y = start + i * pitch;
            boolean active = selected == e;
            boolean over = hit(x, y, PAGE, pitch - 1, () -> choose(row));
            if (active || over) g.fill(x, y, x + PAGE, y + pitch - 1, active ? TEAL : 0x3fba7731);
            if (active) g.fill(x, y, x + 2, y + pitch - 1, GOLD);
            g.drawItem(e.icon(), x + 4, y + 2);
            var label = fit(e.title(), PAGE - 34);
            g.drawText(textRenderer, label, x + 25, y + 6, active ? PAPER : over ? RED : INK, false);
            if (over || active) center(g, "›", x + PAGE - 7, y + 6, active ? GOLD : RED);
            if (over && (!label.equals(e.title()) || chapter.equals(HOME))) {
                tooltip = Text.literal(e.title() + " • " + tr("chapter." + row.chapter));
            }
        }
    }

    private void pager(DrawContext g, int x, int y) {
        int count = (rows.size() + capacity() - 1) / capacity();
        if (count <= 1) {
            if (!chapter.equals(HOME)) {
                boolean over = hit(x, y, PAGE, 17, this::goHome);
                center(g, "‹  " + tr("chapter.home"), x + PAGE/2, y + 4, over ? RED : MUTED);
            }
            return;
        }
        arrow(g, x + 35, y, false, first > 0, () -> page(-1));
        arrow(g, x + PAGE - 55, y, true, first + capacity() < rows.size(), () -> page(1));
        center(g, (first / capacity() + 1) + " / " + count, x + PAGE / 2, y + 4, MUTED);
    }

    private void tile(DrawContext g, Entry e, int x, int y, Runnable onClick) {
        tile(g, e, x, y, e == selected, onClick);
    }

    private void tile(DrawContext g, Entry e, int x, int y, boolean active, Runnable onClick) {
        boolean over = hit(x, y, 32, 30, onClick);
        frame(g, x, y, 32, 30, active, over);
        g.drawItem(active && tab.equals("blade_dance") ? catalog.infused.get(e.icon().getItem()) : e.icon(), x + 8, y + 7);
        if (over) tooltip = Text.literal(e.title());
    }

    private int articlePage(DrawContext g, int y) {
        if (selected == null) {
            if (chapter.equals(MAIL) && inbox.isEmpty()) {
                y = heading(g, y, tr("chapter.mail"), new ItemStack(Items.PAPER));
                return paragraph(g, tr("text.post"), RIGHT, y, PAGE, INK);
            }
            ornament(g, RIGHT + PAGE / 2, 146, 60);
            return y;
        }
        String id = selected.id();
        var stack = selected.icon();
        Item item = stack.getItem();
        if (chapter.equals(SOLAR) && catalog.powers.get(item) == selected) return ability(g, y);
        if (chapter.equals(SOLAR) && id.equals("blade_dance")) return bladeDance(g, y);
        y = heading(g, y, selected.title(), stack);
        if (chapter.equals(SOLAR) && catalog.armorPowers.get(item) == selected) {
            var set = ru.purpir.solar.ArmorSet.of(stack);
            int x = RIGHT + PAGE / 2 - 60;
            for (var piece : set.pieces) {
                slot(g, catalog.infused.get(piece), x, y, () -> showRecipe(piece, false));
                x += 32;
            }
            y += 33;
            for (int tier : new int[]{1, 2, 4}) {
                String name = solar(set.key + "." + tier);
                y = paragraph(g, tier + "/4  " + name, RIGHT, y, PAGE, TEAL);
                y = paragraph(g, solar(set.key + ".body." + tier), RIGHT, y - 3, PAGE, INK);
            }
            return paragraph(g, tr("sets.hud"), RIGHT, y + 3, PAGE, MUTED);
        }
        if (chapter.equals(MAIL)) return mail(g, y);
        if (chapter.equals(SOLAR) && id.equals("awakening")) return awakening(g, y);
        if (id.equals("event_altar") || id.equals("altar")) {
            plate(g, ALTAR, RIGHT + 26, y + 3, 162, 91);
            y += 108;
        }
        if (chapter.equals("dungeons")) y = illustration(g, id, y);
        if (chapter.equals("creatures")) y = creaturePortrait(g, id, y);
        boolean article = catalog.articles.get(item) == selected;
        y = paragraph(g, selected.body(), RIGHT, y, PAGE, INK);
        if (!selected.elements().isEmpty()) return elementIcons(g, y, selected.elements());
        if (article) {
            y = recipeLinks(g, item, RIGHT, y, PAGE);
            if (item == ModItems.ELEMENTAL_SWORD) return elementalSkills(g,y);
            if (catalog.armorPowers.containsKey(item)) {
                var set = catalog.armorPowers.get(item);
                button(g, RIGHT, y, PAGE, set.title() + "  ›", () -> open(SOLAR, set, true));
                y += 22;
            }
            if (catalog.powers.containsKey(item)) {
                button(g, RIGHT, y, PAGE, tr("chapter.solar"), () -> open(SOLAR, catalog.powers.get(item), true));
                y += 22;
            }
        }
        if (chapter.equals(SOLAR)) {
            button(g, RIGHT, y, PAGE, tr("tab.powers") + "  ›", () -> open(SOLAR, null, true));
            return y + 22;
        }
        if (id.equals("post")) {
            button(g, RIGHT, y, PAGE, tr("chapter.mail") + "  ›", () -> open(MAIL, null, true));
            return y + 22;
        }
        if (id.equals("reading")) {
            button(g, RIGHT, y, PAGE, tr("chapter.recipes") + "  ›", () -> open(RECIPES, null, true));
            return y + 22;
        }
        return related(g, id, y);
    }

    private int elementalSkills(DrawContext g, int y) {
        for (int i=0; i<12; i++) {
            if (i%3==0) {
                var form = ru.purpir.event.ElementalSword.ELEMENTS.get(i/3);
                center(g, "Alt + " + (i/3+1) + " · " + form.getDisplayName().getString(), RIGHT+PAGE/2,y+5,TEAL);
                y += 22;
            }
            g.drawTexture(RenderPipelines.GUI_TEXTURED, ru.purpir.client.render.ElementalHud.icon(i),
                RIGHT,y,0,0,24,24,32,32,32,32);
            String name = tr("blade.key","ZXC".charAt(i%3),tr("blade."+i),ru.purpir.event.ElementalSword.COOLDOWN[i]);
            y = Math.max(y+29,paragraph(g,name,RIGHT+29,y+5,PAGE-29,RED));
            y = paragraph(g,tr("blade."+i+".info"),RIGHT,y,PAGE,INK);
        }
        return y;
    }

    private int elementIcons(DrawContext g, int y, List<ElementIcon> elements) {
        int mid = RIGHT + PAGE / 2;
        boolean reaction = elements.size() == 2 || elements.size() == 3;
        int spacing = reaction ? 48 : PAGE / elements.size();
        y = Math.max(y + 5, END - scroll - (reaction ? 80 : 64));
        ornament(g, mid, y + 4, 62);
        y += 16;
        if (reaction) {
            center(g, tr("reaction_elements"), mid, y, MUTED);
            y += 16;
        }
        for (int i = 0; i < elements.size(); i++) {
            var element = elements.get(i);
            int x = mid - (elements.size() - 1) * spacing / 2 + i * spacing;
            if (reaction && i > 0) center(g, "+", x - spacing / 2, y + 9, MUTED);
            frame(g, x - 13, y, 26, 26, false, false);
            g.drawTexture(RenderPipelines.GUI_TEXTURED, element.texture(), x - 8, y + 5,
                0, 0, 16, 16, 16, 16);
            center(g, element.name(), x, y + 31, TEAL);
        }
        return y + 48;
    }

    private int creaturePortrait(DrawContext g, String id, int y) {
        var type = catalog.creatures.get(id);
        int mid = RIGHT + PAGE / 2;
        if (type == null) {
            if (!id.equals("rift") && !id.equals("soul")) return y;
            BestiaryEffects.draw(g, id, mid, y + 52);
            return y + 110;
        }
        if (portrait == null || portrait.getType() != type || portrait.getEntityWorld() != client.world) {
            portrait = type.create(client.world, SpawnReason.LOAD);
        }
        if (portrait == null) return y;
        if (type == ModEntities.CAVE_FIREFLY) {
            BestiaryEffects.draw(g, id, mid, y + 52);
        } else {
            // InventoryScreen draws in screen space, outside the book's scaled coordinate system.
            int size = Math.round(82 * scale / Math.max(portrait.getHeight(), portrait.getWidth()));
            var m = g.getMatrices();
            m.pushMatrix();
            m.identity();
            InventoryScreen.drawEntity(g, Math.round(left + (RIGHT + 32) * scale), Math.round(top + y * scale),
                Math.round(left + (RIGHT + PAGE - 32) * scale), Math.round(top + (y + 105) * scale), size, 0,
                left + scale * Math.clamp(mx, RIGHT + 65, RIGHT + PAGE - 65),
                top + scale * Math.clamp(my, y + 25, y + 75), portrait);
            m.popMatrix();
        }
        center(g, tr("hp", Math.round(portrait.getMaxHealth())), mid, y + 109, RED);
        return y + 129;
    }

    private int illustration(DrawContext g, String id, int y) {
        int i = switch (id) {
            case "city" -> 0;
            case "railway" -> 1;
            case "residents" -> 2;
            case "factory" -> 3;
            case "guardians" -> 9;
            case "power" -> 7;
            case "throne" -> 8;
            default -> -1;
        };
        if (i < 0) return y;
        g.drawTexture(RenderPipelines.GUI_TEXTURED, DISTRICTS, RIGHT + 47, y, i % 2 * 92, i / 2 * 56,
            120, 73, 92, 56, 184, 336);
        return y + 82;
    }

    private int related(DrawContext g, String id, int y) {
        List<? extends ItemConvertible> links = switch (id) {
            case "first" -> List.of(ModItems.FIBER, ModItems.BAG, ModItems.ZINC_KNIFE, ModItems.SOLAR_CRYSTAL);
            case "route" -> List.of(ModItems.BRONZE_INGOT, ModItems.VACUUMITE_MAGNET, ModItems.TITANIUM_INGOT);
            case "weeding", "weed" -> List.of(ModItems.ZINC_KNIFE, ModItems.FIBER);
            case "harvest", "hogweed", "effects" -> List.of(ModItems.HOGWEED_JUICE, ModItems.LIMESTONE_DUST, ModBlocks.HOGWEED_PASTE);
            case "syrup" -> List.of(ModItems.ZINC_KNIFE, MapleBlocks.LOG, ModItems.MAPLE_SAP, ModBlocks.COOKING_POT, ModItems.MAPLE_SYRUP);
            case "bags" -> List.of(ModItems.BAG, CityGear.PACK);
            case "fracture" -> List.of(ModItems.CRACK_HAMMER);
            case "crushing" -> List.of(ModBlocks.CRUSHER, ModItems.LIMESTONE_DUST, ModItems.CRYSTAL_DUST, ModItems.OBSIDIAN_PLATE);
            case "enrichment" -> List.of(ModBlocks.ENRICHMENT_TABLE, ModItems.EGG_SHELL, ModItems.ENRICHED_EGG_SHELL);
            case "zombie_egg" -> List.of(ModItems.ZOMBIE_PARTICLE, ModItems.SOUL_CORE, ModItems.ZOMBIE_ELEMENT,
                ModItems.ENRICHED_EGG_SHELL, ModBlocks.ENRICHMENT_TABLE, ModBlocks.AUTOMATIC_SPAWNER);
            case "skeleton_egg" -> List.of(ModItems.SKELETON_PARTICLE, ModItems.SOUL_CORE, ModItems.SKELETON_ELEMENT,
                ModItems.ENRICHED_EGG_SHELL, ModBlocks.ENRICHMENT_TABLE, ModBlocks.AUTOMATIC_SPAWNER);
            case "farm" -> List.of(ModItems.EGG_SHELL, ModBlocks.AUTOMATIC_PLAYBACK_BLOCK, ModBlocks.AUTOMATIC_SPAWNER);
            case "void" -> List.of(ModItems.VACUUMITE_SWORD);
            case "camp", "cache" -> List.of(ModItems.RUSTED_MINER_KEY, CityGear.PICK);
            case "city", "power" -> List.of(CityGear.FUSE);
            case "factory" -> List.of(CityGear.VAULT_KEY, ModItems.VACUUMITE_INGOT);
            case "guardians" -> List.of(CityGear.WARDEN_SEAL, CityGear.ENGINEER_SEAL, CityGear.BORER_SEAL, CityGear.CORE, CityGear.BLUEPRINT);
            case "throne" -> List.of(CityGear.CROWN, CityGear.ROYAL_PICKAXE, CityGear.ANCIENT_CRYSTAL);
            case "residents" -> List.of(CityGear.PACK, CityGear.PICK, CityGear.HELMET);
            case "overworld" -> List.of(ModBlocks.ZINC_ORE, ModBlocks.DEEPSLATE_COBALT_ORE, ModBlocks.DEEPSLATE_TITANIUM_ORE);
            case "labyrinths" -> List.of(ModBlocks.DEEPSLATE_ZINC_ORE, ModBlocks.DEEPSLATE_COBALT_ORE, ModBlocks.DEEPSLATE_TITANIUM_ORE);
            case "end" -> List.of(ModBlocks.BRONZE_ORE, ModBlocks.VACUUMITE_ORE, ModBlocks.VOID_EYE_PLANT);
            case "flora", "amethyst" -> List.of(ModBlocks.SOLAR_IRIS, ModBlocks.CRYSTAL_GROWTH);
            case "maple_forest" -> List.of(MapleBlocks.SAPLING, MapleBlocks.LOG, MapleBlocks.FERN, MapleBlocks.GOLDENROD, ModItems.MAPLE_SAP);
            default -> List.of();
        };
        if (links.isEmpty()) return y;
        ornament(g, RIGHT + PAGE / 2, y + 5, 65);
        int x = RIGHT + (PAGE - links.size() * 31 + 6) / 2;
        for (var link : links) {
            Item item = link.asItem();
            slot(g, new ItemStack(item), x, y + 17, () -> openArticle(item));
            x += 31;
        }
        return y + 46;
    }

    private void openArticle(Item item) {
        open(catalog.sections.get(item), catalog.articles.get(item), true);
    }

    private int mail(DrawContext g, int y) {
        var letter = catalog.messages.get(selected.id());
        y = paragraph(g, selected.body(), RIGHT, y, PAGE, INK);
        if (letter == null || letter.reward().isEmpty()) return y;
        ornament(g, RIGHT + PAGE / 2, y + 3, 64);
        var reward = letter.reward();
        y += 14;
        frame(g, RIGHT + 3, y, 26, 26, false, false);
        g.drawItem(reward, RIGHT + 8, y + 5);
        g.drawText(textRenderer, fit(reward.getName().getString() + " × " + reward.getCount(), PAGE - 40),
            RIGHT + 36, y + 9, INK, false);
        if (letter.pending()) {
            if (client.player != null && client.player.isSpectator()) {
                return paragraph(g, tr("mail.spectator"), RIGHT, y + 34, PAGE, RED);
            }
            button(g, RIGHT, y + 34, PAGE, tr("mail.claim"), () -> ClientPlayNetworking.send(new Mail.Claim(letter.id())));
        } else center(g, tr("mail.claimed"), RIGHT + PAGE / 2, y + 39, TEAL);
        return y + 55;
    }

    private int awakening(DrawContext g, int y) {
        center(g, solar("guide.caveborn.solar.awakening.recipe"), RIGHT + PAGE / 2, y + 2, TEAL);
        y = paragraph(g, selected.body(), RIGHT, y + 20, PAGE, INK);
        for (int i = 1; i <= SolarAwakening.MAX_RANK; i++) {
            String input = i == 1 ? "0" : SolarAwakening.numeral(i - 1);
            int color = switch (i) {
                case 1 -> 0xffffce62;
                case 2 -> 0xff89f5ee;
                default -> 0xffeda4ff;
            };
            g.fill(RIGHT, y, RIGHT + PAGE, y + 16, 0xff303237);
            g.fill(RIGHT, y, RIGHT + 3, y + 16, color);
            center(g, input + " + " + input + " → " + SolarAwakening.numeral(i), RIGHT + 41, y + 4, color);
            g.drawText(textRenderer, solar("guide.caveborn.solar.awakening.icon." + i), RIGHT + 81, y + 4, color, false);
            y += 17;
        }
        y = paragraph(g, solar("guide.caveborn.solar.awakening.rules"), RIGHT, y + 5, PAGE, INK);
        for (var e : catalog.chapters.get(SOLAR)) {
            var item = e.icon().getItem();
            if (catalog.powers.get(item) != e || !SolarAwakening.supportsItem(item)) continue;
            button(g, RIGHT, y, PAGE, e.title() + "  ›", () -> {
                open(SOLAR, e, true);
                rank = 1;
            });
            y += 22;
        }
        return y;
    }

    private int bladeDance(DrawContext g, int y) {
        if (variant == 0) {
            y = heading(g, y, selected.title(), selected.icon());
            y = paragraph(g, selected.body(), RIGHT, y, PAGE, INK);
            button(g, RIGHT, y + 4, PAGE, solar("guide.caveborn.solar.section.crafting") + "  ›",
                () -> open(SOLAR, lookup("crafting"), true));
            return y + 27;
        }
        var blade = BladeDance.MATERIALS.get(variant - 1);
        var power = catalog.powers.get(blade.item);
        y = heading(g, y, power.title(), catalog.infused.get(blade.item));
        y = paragraph(g, selected.title(), RIGHT, y, PAGE, TEAL);
        y = paragraph(g, solar(blade.descriptionKey()), RIGHT, y, PAGE, INK);
        ornament(g, RIGHT + PAGE / 2, y + 8, 62);
        y = paragraph(g, tr("blade_dance.base"), RIGHT, y + 22, PAGE, RED);
        y = paragraph(g, power.body(), RIGHT, y, PAGE, INK);
        button(g, RIGHT, y + 4, PAGE, tr("tab.powers") + "  ›", () -> open(SOLAR, power, true));
        return y + 27;
    }

    private int ability(DrawContext g, int y) {
        ItemStack stack = selected.icon();
        Item item = stack.getItem();
        y = heading(g, y, selected.title(), stack);
        if (SolarAwakening.supportsItem(item)) {
            for (int i = 0; i <= SolarAwakening.MAX_RANK; i++) {
                int value = i;
                int x = RIGHT + (i == 0 ? 0 : 79 + (i - 1) * 46);
                int w = i == 0 ? 75 : 42;
                boolean over = hit(x, y, w, 18, () -> { rank = value; scroll = 0; });
                frame(g, x, y, w, 18, rank == i, over);
                center(g, i == 0 ? tr("base") : SolarAwakening.numeral(i), x + w / 2, y + 5, rank == i ? PAPER : RED);
            }
            y += 27;
        }
        String body = selected.body();
        if (rank != 0) {
            y = paragraph(g, solar("tooltip.caveborn.solar_awakening", SolarAwakening.numeral(rank)), RIGHT, y, PAGE, RED);
            body = solar(selected.id() + ".awakening." + rank);
        }
        y = paragraph(g, body, RIGHT, y, PAGE, INK);
        var blade = BladeDance.material(item);
        if (blade != null) {
            button(g, RIGHT, y + 3, PAGE, tr("tab.blade_dance") + "  ›", () -> {
                open(SOLAR, lookup("blade_dance"), true);
                variant = BladeDance.MATERIALS.indexOf(blade) + 1;
            });
            y += 26;
        }
        ornament(g, RIGHT + PAGE / 2, y + 7, 62);
        y += 22;
        if (rank == 0 && !catalog.infused.get(item).isEmpty()) {
            int mid = RIGHT + PAGE / 2;
            center(g, tr("infusion_cost"), mid, y, MUTED);
            y += 16;
            slot(g, stack, mid - 61, y, () -> showRecipe(item, false));
            center(g, "+", mid - 27, y + 8, MUTED);
            slot(g, new ItemStack(ModItems.SOLAR_CRYSTAL), mid - 17, y, () -> open(SOLAR, lookup("crystal"), true));
            center(g, "→", mid + 22, y + 8, MUTED);
            slot(g, catalog.infused.get(item), mid + 37, y, () -> open(SOLAR, lookup("crafting"), true));
            y += 32;
        }
        boolean over = hit(RIGHT, y, PAGE, 18, () -> {
            var target = SolarAwakening.supportsItem(item) ? "awakening" : "crafting";
            open(SOLAR, lookup(target), true);
        });
        String text = solar("guide.caveborn.solar.section." + (SolarAwakening.supportsItem(item) ? "awakening" : "crafting"));
        center(g, text + "  ›", RIGHT + PAGE / 2, y + 4, over ? RED : TEAL);
        return y + 22;
    }

    private int recipeLinks(DrawContext g, Item item, int x, int y, int w) {
        for (boolean used : List.of(false, true)) {
            int size = recipes.pages(item, used).size();
            if (size == 0 || recipe == item && usages == used) continue;
            button(g, x, y, w, tr(used ? "uses" : "obtain", size), () -> showRecipe(item, used));
            y += 22;
        }
        return y;
    }

    private int recipePage(DrawContext g, int y) {
        var stack = new ItemStack(recipe);
        var pages = recipes.pages(recipe, usages);
        y = heading(g, y, stack.getName().getString(), stack);
        var article = catalog.articles.get(recipe);
        var id = Registries.ITEM.getId(recipe);
        String source = PREFIX + "source." + id.getPath();
        boolean hasSource = !usages && id.getNamespace().equals("minecraft") && I18n.hasTranslation(source);
        if (pages.isEmpty()) {
            String body = article == null ? tr("no_recipe") : article.body();
            y = paragraph(g, hasSource ? I18n.translate(source) : body, RIGHT, y, PAGE, INK);
            return recipeLinks(g, recipe, RIGHT, y, PAGE);
        }
        var page = pages.get(variant);
        int mid = RIGHT + PAGE / 2;
        if (pages.size() > 1) {
            arrow(g, RIGHT, y, false, true, () -> turn(-1, pages.size()));
            arrow(g, RIGHT + PAGE - 20, y, true, true, () -> turn(1, pages.size()));
            center(g, tr(usages ? "uses" : "obtain", (variant + 1) + "/" + pages.size()), mid, y + 4, MUTED);
            y += 20;
        }
        String station = fit(page.label().getString(), PAGE - 26);
        int labelX = mid - textRenderer.getWidth(station) / 2;
        if (!page.station().isEmpty()) {
            labelX += 10;
            int x = labelX - 21;
            if (hit(x, y, 17, 17, () -> showRecipe(page.station().getItem(), false))) hovered = page.station();
            g.drawItem(page.station(), x, y);
        }
        g.drawText(textRenderer, station, labelX, y + 4, TEAL, false);
        y += 23;
        boolean crafting = page.station().isOf(Items.CRAFTING_TABLE);
        int cols = crafting ? 3 : page.columns();
        int nRows = crafting ? 3 : (page.inputs().size() + cols - 1) / cols;
        int x = mid - (cols * 26 + 74) / 2;
        for (int row = 0; row < nRows; row++) {
            for (int col = 0; col < cols; col++) {
                int i = row * page.columns() + col;
                var options = col < page.columns() && i < page.inputs().size() ? page.inputs().get(i) : List.<ItemStack>of();
                int pos = options.isEmpty() ? 0 : (int)(System.currentTimeMillis() / 1600 % options.size());
                var ingredient = options.isEmpty() ? ItemStack.EMPTY : options.get(pos);
                slot(g, ingredient, x + col * 26, y + row * 26, () -> showRecipe(ingredient.getItem(), false));
            }
        }
        int ax = x + cols * 26 + 8, cy = y + nRows * 13;
        g.fill(ax, cy - 2, ax + 19, cy + 2, MUTED);
        for (int i = 0; i < 7; i++) g.fill(ax + 18 + i, cy - 7 + i, ax + 19 + i, cy + 7 - i, MUTED);
        frame(g, ax + 35, cy - 16, 32, 32, true, false);
        slot(g, page.result(), ax + 39, cy - 12, () -> showRecipe(page.result().getItem(), false));
        y += nRows * 26 + 9;
        if (!page.note().getString().isBlank()) y = paragraph(g, page.note().getString(), RIGHT, y, PAGE, MUTED);
        if (pages.size() > 1) {
            int start = variant / 8 * 8, count = Math.min(8, pages.size() - start);
            for (int i = 0; i < count; i++) {
                int index = start + i;
                var option = pages.get(index);
                var icon = usages ? option.result() : option.sample();
                int px = mid - count * 13 + i * 26;
                boolean over = slot(g, icon, px, y, () -> { variant = index; scroll = 0; });
                if (index == variant) g.fill(px, y + 25, px + 24, y + 27, RED);
                if (over) {
                    hovered = ItemStack.EMPTY;
                    tooltip = option.label().copy().append(" • ").append(icon.getName());
                }
            }
            y += 35;
        }
        if (article != null) {
            button(g, RIGHT, y, PAGE, tr("details"), () -> openArticle(recipe));
            y += 22;
        }
        y = recipeLinks(g, recipe, RIGHT, y, PAGE);
        if (hasSource) y = paragraph(g, I18n.translate(source), RIGHT, y + 4, PAGE, INK);
        center(g, tr("ingredient"), mid, y + 4, MUTED);
        return y + 14;
    }

    private void turn(int delta, int count) {
        variant = Math.floorMod(variant + delta, count);
        scroll = 0;
    }

    private boolean slot(DrawContext g, ItemStack stack, int x, int y, Runnable action) {
        boolean over = !stack.isEmpty() && hit(x, y, 24, 24, action);
        g.fill(x, y, x + 24, y + 24, 0xff957147);
        g.fill(x + 1, y + 1, x + 24, y + 24, 0xfffff9de);
        g.fill(x + 1, y + 1, x + 23, y + 23, over ? 0xffffd66b : 0xffd7bf91);
        if (stack.isEmpty()) return false;
        g.drawItem(stack, x + 4, y + 4);
        g.drawStackOverlay(textRenderer, stack, x + 4, y + 4);
        if (over) hovered = stack;
        return over;
    }

    private int heading(DrawContext g, int y, String name, ItemStack icon) {
        frame(g, RIGHT, y, 26, 26, false, false);
        g.drawItem(icon, RIGHT + 5, y + 5);
        var lines = textRenderer.wrapLines(Text.literal(name), PAGE - 34);
        int lineY = y + (lines.size() == 1 ? 9 : 3);
        for (var line : lines) {
            g.drawText(textRenderer, line, RIGHT + 33, lineY, RED, false);
            lineY += 11;
        }
        y = Math.max(y + 34, lineY + 6);
        ornament(g, RIGHT + PAGE / 2, y, PAGE/2 - 1);
        return y + 12;
    }

    private int paragraph(DrawContext g, String value, int x, int y, int w, int color) {
        for (String para : value.split("\n")) {
            if (para.isBlank()) y += 5;
            else for (OrderedText line : textRenderer.wrapLines(Text.literal(para), w)) {
                g.drawText(textRenderer, line, x, y, color, false);
                y += 12;
            }
        }
        return y + 7;
    }

    private void sectionTitle(DrawContext g, int x, String text) {
        large(g, text, x + PAGE/2, 24, 1.3f, RED);
        ornament(g, x + PAGE/2, 41, PAGE/2);
    }

    private void large(DrawContext g, String text, int x, int y, float size, int color) {
        float s = Math.min(size, (PAGE - 34f) / textRenderer.getWidth(text));
        var m = g.getMatrices();
        m.pushMatrix();
        m.translate(Math.round(x - textRenderer.getWidth(text) * s / 2), y);
        m.scale(s, s);
        g.drawText(textRenderer, text, 0, 0, color, false);
        m.popMatrix();
    }

    private void center(DrawContext g, String text, int x, int y, int color) {
        g.drawText(textRenderer, text, x - textRenderer.getWidth(text) / 2, y, color, false);
    }

    private String fit(String text, int width) {
        return textRenderer.getWidth(text) <= width ? text : textRenderer.trimToWidth(text, width - 7) + "…";
    }

    private void diamond(DrawContext g, int x, int y, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(x - half, y + i, x + 1 + half, y + i + 1, color);
        }
    }

    private void ornament(DrawContext g, int mid, int y, int r) {
        g.fill(mid - r, y, mid + r, y + 1, RULE);
        diamond(g, mid, y, 3, 0xffa76b31);
        diamond(g, mid, y, 1, PAPER);
        diamond(g, mid - 9, y, 1, MUTED);
        diamond(g, mid + 9, y, 1, MUTED);
    }

    private void plate(DrawContext g, Identifier art, int x, int y, int w, int h) {
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, 0xff653b26);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xffe6b866);
        g.drawTexture(RenderPipelines.GUI_TEXTURED, art, x, y, 0, 0, w, h, w, h);
        for (int dx : new int[]{x - 1, x + w}) for (int dy : new int[]{y - 1, y + h}) {
            diamond(g, dx, dy, 4, MUTED);
            diamond(g, dx, dy, 2, GOLD);
        }
    }

    private void frame(DrawContext g, int x, int y, int w, int h, boolean active, boolean over) {
        int stroke = active ? INK : over ? 0xff9d4a20 : 0xffae8050;
        int face = active ? TEAL : over ? 0xffffdf93 : 0xffefdaa9;
        g.fill(x + 2, y, x + w - 2, y + h, stroke);
        g.fill(x, y + 2, x + w, y + h - 2, stroke);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, stroke);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, face);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, face);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, active ? GOLD : 0xfffff6ce);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 1, active ? 0xff143730 : 0xffd5af73);
    }

    private void button(DrawContext g, int x, int y, int w, String label, Runnable action) {
        boolean over = hit(x, y, w, 19, action);
        frame(g, x, y, w, 19, !over, over);
        center(g, fit(label, w - 7), x + w / 2, y + 5, over ? INK : PAPER);
    }

    private void arrow(DrawContext g, int x, int y, boolean forward, boolean enabled, Runnable action) {
        boolean over = enabled && hit(x, y, 20, 17, action);
        int color = enabled ? over ? RED : MUTED : RULE;
        int shaft = x + (forward ? 3 : 9);
        g.fill(shaft, y + 7, shaft + 8, y + 10, color);
        for (int i = 0; i < 6; i++) {
            int px = x + (forward ? 16 - i : 3 + i);
            g.fill(px, y + 8 - i, px + 1, y + 9 + i, color);
        }
    }

    private boolean hit(int x, int y, int w, int h, Runnable action) {
        int end = y + h;
        if (inPage) {
            y = Math.max(y, TOP);
            end = Math.min(end, END);
        }
        var hit = new Hit(x, y, w, end - y, action);
        hits.add(hit);
        return hit.contains(mx, my);
    }

    private int thumbHeight() {
        return Math.max(12, (END - TOP) * (END - TOP) / (maxScroll + END - TOP));
    }

    private void scrollbar(DrawContext g) {
        int thumb = thumbHeight();
        int y = TOP + (END - TOP - thumb) * scroll / maxScroll;
        g.fill(503, TOP, 505, END, RULE);
        g.fill(502, y, 506, y + thumb, MUTED);
        hit(500, TOP, 8, END - TOP, () -> {
            dragging = true;
            dragTo(my);
        });
    }

    private void dragTo(double y) {
        int thumb = thumbHeight();
        double fraction = (y - TOP - thumb / 2.0) / (END - TOP - thumb);
        scroll = Math.clamp(Math.round(fraction * maxScroll), 0, maxScroll);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int direction = (int)Math.signum(vertical);
        if (direction == 0) return false;
        if (chapter.equals(HOME) || x < left + W * scale / 2) {
            if (!armorSets()) page(-direction);
        } else scroll = Math.clamp(scroll - direction * 24, 0, maxScroll);
        return true;
    }

    private Click local(Click click) {
        return new Click((click.x() - left) / scale, (click.y() - top) / scale, click.buttonInfo());
    }

    @Override public boolean mouseClicked(Click click, boolean twice) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            back();
            return true;
        }
        Click point = local(click);
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (var hit : hits) {
                if (hit.contains(point.x(), point.y())) {
                    setFocused(null);
                    hit.action.run();
                    return true;
                }
            }
            if (point.x() >= LEFT && point.x() < LEFT + PAGE &&
                    point.y() >= search.getY() - 6 && point.y() < search.getY() + 14) {
                setFocused(search);
                search.mouseClicked(point, twice);
                return true;
            }
        }
        return super.mouseClicked(point, twice);
    }

    @Override public boolean mouseDragged(Click click, double dx, double dy) {
        if (!dragging) return super.mouseDragged(local(click), dx / scale, dy / scale);
        dragTo(local(click).y());
        return true;
    }

    @Override public boolean mouseReleased(Click click) {
        dragging = false;
        return super.mouseReleased(local(click));
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ENTER && search.isFocused() && !rows.isEmpty()) {
            choose(rows.get(first));
            return true;
        }
        if (!search.isFocused()) {
            switch (input.key()) {
                case GLFW.GLFW_KEY_BACKSPACE -> back();
                case GLFW.GLFW_KEY_HOME -> goHome();
                case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                    if (!armorSets()) page(input.key() == GLFW.GLFW_KEY_LEFT ? -1 : 1);
                }
                default -> { return super.keyPressed(input); }
            }
            return true;
        }
        return super.keyPressed(input);
    }

    @Override public void close() { client.setScreen(parent); }

    @Override public boolean shouldPause() { return parent != null && parent.shouldPause(); }
}
