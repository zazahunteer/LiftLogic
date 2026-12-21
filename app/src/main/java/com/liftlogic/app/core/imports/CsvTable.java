package com.liftlogic.app.core.imports;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** A CSV file as rows of cells. Commas, semicolons and tabs may separate the cells, and a cell may have several lines. */
public final class CsvTable {
    private static final char[] SEPARATORS = {',', ';', '\t'};
    private static final char MARK = '\uFEFF';

    private final List<String> header;
    private final List<List<String>> rows;

    private CsvTable(List<String> header, List<List<String>> rows) {
        this.header = header;
        this.rows = rows;
    }

    /** Files saved again in Excel may be UTF-16; everything else is read as UTF-8. */
    public static String decode(byte[] file) {
        boolean little = file.length > 1 && file[0] == (byte) 0xFF && file[1] == (byte) 0xFE;
        boolean big = file.length > 1 && file[0] == (byte) 0xFE && file[1] == (byte) 0xFF;
        Charset charset = little || big ? StandardCharsets.UTF_16 : StandardCharsets.UTF_8;
        return new String(file, charset);
    }

    public static CsvTable parse(String text) {
        String clean = !text.isEmpty() && text.charAt(0) == MARK ? text.substring(1) : text;
        List<List<String>> all = split(clean, separator(clean));
        if (all.isEmpty()) {
            return new CsvTable(Collections.emptyList(), Collections.emptyList());
        }
        List<String> names = new ArrayList<>();
        for (String name : all.get(0)) {
            names.add(name.trim().toLowerCase(Locale.ROOT));
        }
        return new CsvTable(names, all.subList(1, all.size()));
    }

    /** The one that is found most often in the first line. */
    private static char separator(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        char best = SEPARATORS[0];
        long most = 0;
        for (char candidate : SEPARATORS) {
            long found = first.chars().filter(c -> c == candidate).count();
            if (found > most) {
                most = found;
                best = candidate;
            }
        }
        return best;
    }

    private static List<List<String>> split(String text, char separator) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    cell.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = false;
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == separator) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n') {
                endRow(rows, row, cell);
                row = new ArrayList<>();
            } else if (c != '\r') {
                cell.append(c);
            }
        }
        endRow(rows, row, cell);
        return rows;
    }

    private static void endRow(List<List<String>> rows, List<String> row, StringBuilder cell) {
        row.add(cell.toString());
        cell.setLength(0);
        if (row.size() > 1 || !row.get(0).trim().isEmpty()) {
            rows.add(row);
        }
    }

    public int size() {
        return rows.size();
    }

    /** The first of these columns that the file has, or -1. */
    public int column(String... names) {
        for (String name : names) {
            int found = header.indexOf(name);
            if (found >= 0) {
                return found;
            }
        }
        return -1;
    }

    public boolean has(String... names) {
        return header.containsAll(Arrays.asList(names));
    }

    /** The text of a cell without spaces around it; empty when the row or the file does not have it. */
    public String cell(int row, int column) {
        List<String> cells = rows.get(row);
        return column < 0 || column >= cells.size() ? "" : cells.get(column).trim();
    }
}
