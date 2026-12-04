package fr.allan.zenclient.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

public final class PixelFont {
    public static final int WIDTH = 5;
    public static final int HEIGHT = 7;
    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    private PixelFont() {
    }

    private static void glyph(char c, String... rows) {
        GLYPHS.put(c, rows);
    }

    public static int columns(String text) {
        return text.isEmpty() ? 0 : text.length() * 6 - 1;
    }

    public static int width(String text, int cell) {
        return columns(text) * cell;
    }

    public static void draw(GuiGraphics g, String text, int x, int y, int cell, int[] colors, int reveal) {
        for (int i = 0; i < text.length(); i++) {
            String[] rows = GLYPHS.getOrDefault(Character.toUpperCase(text.charAt(i)), GLYPHS.get(' '));
            int color = colors[Math.min(i, colors.length - 1)];
            int left = i * 6;

            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if (rows[row].charAt(col) == '#' && left + col < reveal) {
                        int px = x + (left + col) * cell;
                        int py = y + row * cell;
                        g.fill(px, py, px + cell, py + cell, color);
                    }
                }
            }
        }
    }

    public static List<int[]> cells(String text) {
        List<int[]> out = new ArrayList<>();

        for (int i = 0; i < text.length(); i++) {
            String[] rows = GLYPHS.getOrDefault(Character.toUpperCase(text.charAt(i)), GLYPHS.get(' '));

            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if (rows[row].charAt(col) == '#') {
                        out.add(new int[]{i * 6 + col, row, i});
                    }
                }
            }
        }

        return out;
    }

    public static void drawRow(GuiGraphics g, String text, int x, int y, int cell, int row, int color, int shift) {
        for (int i = 0; i < text.length(); i++) {
            String[] rows = GLYPHS.getOrDefault(Character.toUpperCase(text.charAt(i)), GLYPHS.get(' '));
            int left = i * 6;

            for (int col = 0; col < 5; col++) {
                if (rows[row].charAt(col) == '#') {
                    int px = x + (left + col) * cell + shift;
                    int py = y + row * cell;
                    g.fill(px, py, px + cell, py + cell, color);
                }
            }
        }
    }

    static {
        glyph('A', ".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
        glyph('B', "####.", "#...#", "#...#", "####.", "#...#", "#...#", "####.");
        glyph('C', ".####", "#....", "#....", "#....", "#....", "#....", ".####");
        glyph('D', "####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####.");
        glyph('E', "#####", "#....", "#....", "####.", "#....", "#....", "#####");
        glyph('F', "#####", "#....", "#....", "####.", "#....", "#....", "#....");
        glyph('G', ".####", "#....", "#....", "#.###", "#...#", "#...#", ".###.");
        glyph('H', "#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#");
        glyph('I', "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####");
        glyph('J', "..###", "....#", "....#", "....#", "#...#", "#...#", ".###.");
        glyph('K', "#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#");
        glyph('L', "#....", "#....", "#....", "#....", "#....", "#....", "#####");
        glyph('M', "#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#");
        glyph('N', "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#");
        glyph('O', ".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
        glyph('P', "####.", "#...#", "#...#", "####.", "#....", "#....", "#....");
        glyph('Q', ".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#");
        glyph('R', "####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#");
        glyph('S', ".####", "#....", "#....", ".###.", "....#", "....#", "####.");
        glyph('T', "#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..");
        glyph('U', "#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###.");
        glyph('V', "#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#..");
        glyph('W', "#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#");
        glyph('X', "#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#");
        glyph('Y', "#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#..");
        glyph('Z', "#####", "....#", "...#.", "..#..", ".#...", "#....", "#####");
        glyph('0', ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###.");
        glyph('1', "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###.");
        glyph('2', ".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####");
        glyph('3', "####.", "....#", "....#", ".###.", "....#", "....#", "####.");
        glyph('4', "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#.");
        glyph('5', "#####", "#....", "####.", "....#", "....#", "#...#", ".###.");
        glyph('6', ".###.", "#....", "#....", "####.", "#...#", "#...#", ".###.");
        glyph('7', "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#...");
        glyph('8', ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###.");
        glyph('9', ".###.", "#...#", "#...#", ".####", "....#", "....#", ".###.");
        glyph('/', "....#", "....#", "...#.", "..#..", ".#...", "#....", "#....");
        glyph('.', ".....", ".....", ".....", ".....", ".....", ".##..", ".##..");
        glyph('-', ".....", ".....", ".....", "#####", ".....", ".....", ".....");
        glyph(':', ".....", ".##..", ".##..", ".....", ".##..", ".##..", ".....");
        glyph('!', "..#..", "..#..", "..#..", "..#..", "..#..", ".....", "..#..");
        glyph('%', "##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##");
        glyph(' ', ".....", ".....", ".....", ".....", ".....", ".....", ".....");
        glyph('>', ".#...", "..#..", "...#.", "....#", "...#.", "..#..", ".#...");
        glyph('[', ".###.", ".#...", ".#...", ".#...", ".#...", ".#...", ".###.");
        glyph(']', ".###.", "...#.", "...#.", "...#.", "...#.", "...#.", ".###.");
        glyph('_', ".....", ".....", ".....", ".....", ".....", ".....", "#####");
        glyph('+', ".....", "..#..", "..#..", "#####", "..#..", "..#..", ".....");
    }
}
