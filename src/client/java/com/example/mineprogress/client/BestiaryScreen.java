package com.example.mineprogress.client;

import com.example.mineprogress.BlockValues;
import com.example.mineprogress.Journal;
import com.example.mineprogress.MineProgressMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The miner's bestiary: chapters on the left page, their text on the right. */
public class BestiaryScreen extends Screen {
    private static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath(
            MineProgressMod.MOD_ID, "textures/gui/bestiary.png");
    private static final int WIDTH = 320;
    private static final int HEIGHT = 200;
    private static final int INK = 0xFF3B2614;
    private static final int RED = 0xFF8A1F11;
    private static final int TEXT_X = 122;
    private static final int TEXT_Y = 34;
    private static final int TEXT_WIDTH = 180;
    private static final int TEXT_HEIGHT = 150;

    private static final String[][] CHAPTERS = {
            {"Долг Глубин", "Триста лет назад Горная артель спустилась туда, где камень тёплый и поёт. "
                    + "Там, под корнями мира, она заключила сделку: гора отдаёт свои жилы, а люди берут "
                    + "ровно столько, сколько унесут на плечах.\n\nДесять лет договор соблюдали. Потом кто-то "
                    + "построил вагонетку.\n\nСвод рухнул в одну ночь. Гора записала долг на всех, в ком "
                    + "течёт кровь артели. В тебе тоже."},
            {"Первый Мастер", "Его звали только Мастером. Он выковал кирку, которая не ломается, чтобы "
                    + "долг можно было отработать.\n\nОдной жизни ему не хватило. Тогда он разделил своё "
                    + "умение на шестнадцать кирок, от щепки до Всемогущей.\n\nКаждая следующая помнит "
                    + "больше его ударов."},
            {"Лагерь артели", "Когда шахты обрушились, уцелевшие подвесили лагерь в пустоте, куда горе "
                    + "не дотянуться.\n\nПортал Шахтёра ведёт туда и обратно.\n\nИзумруд: кирки и "
                    + "улучшения.\nЛазурит: руны зачарований.\nЗолото: колесо и пыль."},
            {"Ритм забоя", "Гора слышит того, кто не останавливается. Копай без пауз, и доход растёт: "
                    + "это комбо.\n\nРаз в 10-20 минут в породе что-то просыпается: камень, золото, алмазы "
                    + "или сам воздух начинают платить больше.\n\nShift выключает копание по радиусу."},
            {"Колесо и пыль", "Колесо собрали из обломков той самой вагонетки. Ставка: блоки в руке. "
                    + "Чаще всего оно забирает всё, изредка возвращает в пятьдесят раз больше.\n\nПыль "
                    + "осталась от первых копателей. За неё старые руны открываются вновь."},
            {"Команды", "/portal: вернуть портал\n/guide: вернуть эту книгу\n/pickaxe: ваша кирка\n"
                    + "/pickaxe get: вернуть кирку\n/bazaar: дорога в лагерь"},
            {"Летопись добычи", ""}
    };

    private int chapter;
    private int scroll;
    private int maxScroll;

    public BestiaryScreen() {
        super(Component.literal("Бестиарий Шахтёра"));
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = left();
        int y = top();
        graphics.blit(RenderPipelines.GUI_TEXTURED, BOOK, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        graphics.drawString(font, "БЕСТИАРИЙ", x + 24, y + 16, RED, false);
        for (int i = 0; i < CHAPTERS.length; i++) {
            int rowY = y + 36 + i * 18;
            boolean hover = mouseX >= x + 14 && mouseX < x + 108 && mouseY >= rowY - 4 && mouseY < rowY + 14;
            if (i == chapter || hover) {
                graphics.fill(x + 14, rowY - 4, x + 108, rowY + 12, i == chapter ? 0x559A6A2A : 0x309A6A2A);
            }
            graphics.drawString(font, CHAPTERS[i][0], x + 18, rowY, i == chapter ? RED : INK, false);
        }
        graphics.drawString(font, CHAPTERS[chapter][0], x + TEXT_X, y + 16, RED, false);

        graphics.enableScissor(x + TEXT_X, y + TEXT_Y, x + TEXT_X + TEXT_WIDTH, y + TEXT_Y + TEXT_HEIGHT);
        int height = chapter == CHAPTERS.length - 1
                ? drawChronicle(graphics, x + TEXT_X, y + TEXT_Y - scroll)
                : drawText(graphics, CHAPTERS[chapter][1], x + TEXT_X, y + TEXT_Y - scroll);
        graphics.disableScissor();

        maxScroll = Math.max(0, height - TEXT_HEIGHT);
        if (maxScroll > 0) {
            int bar = y + TEXT_Y + scroll * (TEXT_HEIGHT - 24) / maxScroll;
            graphics.fill(x + 305, y + TEXT_Y, x + 307, y + TEXT_Y + TEXT_HEIGHT, 0x403B2614);
            graphics.fill(x + 304, bar, x + 308, bar + 24, 0xFF8A5A22);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private int drawText(GuiGraphics graphics, String text, int x, int y) {
        List<FormattedCharSequence> lines = font.split(Component.literal(text), TEXT_WIDTH - 4);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), x, y + i * 10, INK, false);
        }
        return lines.size() * 10;
    }

    /** Every block the player has mined, most common first. */
    private int drawChronicle(GuiGraphics graphics, int x, int y) {
        Map<String, Integer> mined = minecraft.player.getAttachedOrElse(Journal.MINED, Map.of());
        if (mined.isEmpty()) {
            return drawText(graphics, "Страницы пусты. Ударь по камню, и летопись начнётся.", x, y);
        }
        List<Map.Entry<String, Integer>> rows = mined.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .toList();
        int rowY = y;
        for (Map.Entry<String, Integer> row : rows) {
            Block block = BuiltInRegistries.BLOCK.getValue(ResourceLocation.parse(row.getKey()));
            long price = BlockValues.of(block.defaultBlockState());
            graphics.renderItem(new ItemStack(block), x, rowY);
            String name = font.plainSubstrByWidth(block.getName().getString(), TEXT_WIDTH - 24);
            graphics.drawString(font, name, x + 20, rowY, INK, false);
            graphics.drawString(font, String.format(Locale.ROOT, "%d шт. · %d.%02d MC за блок",
                    row.getValue(), price / 100, price % 100), x + 20, rowY + 9, 0xFF7A5A34, false);
            rowY += 22;
        }
        return rowY - y;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = 0; i < CHAPTERS.length; i++) {
            int rowY = top() + 36 + i * 18;
            if (mouseX >= left() + 14 && mouseX < left() + 108 && mouseY >= rowY - 4 && mouseY < rowY + 14) {
                chapter = i;
                scroll = 0;
                minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 1.0f, 1.0f);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = (int) Math.max(0, Math.min(maxScroll, scroll - vertical * 12));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
