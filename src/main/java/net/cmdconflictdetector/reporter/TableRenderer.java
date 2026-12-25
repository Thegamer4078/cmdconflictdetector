package net.cmdconflictdetector.reporter;

import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;

import java.util.List;

/**
 * ASCII table for console and in-game chat, with pagination.
 * Columns: Comando/Alias | Attivo (Vincitore) | Sovrascritto (Perdente) | Tipo | Gravità.
 */
public final class TableRenderer {

    private static final String[] HEADERS =
            {"Comando/Alias", "Attivo (Vincitore)", "Sovrascritto (Perdente)", "Tipo", "Gravita"};

    private TableRenderer() {
    }

    public static int pageCount(int conflicts, int pageSize) {
        return Math.max(1, (int) Math.ceil(conflicts / (double) Math.max(1, pageSize)));
    }

    /** Renders one page (1-based). */
    public static List<String> renderPage(List<ConflictRecord> conflicts, int page, int pageSize) {
        int per = Math.max(1, pageSize);
        int pages = pageCount(conflicts.size(), per);
        int p = Math.max(1, Math.min(page, pages));
        int from = (p - 1) * per;
        int to = Math.min(conflicts.size(), from + per);
        List<ConflictRecord> slice = conflicts.subList(from, to);

        String[][] rows = new String[slice.size() + 1][];
        rows[0] = HEADERS;
        for (int i = 0; i < slice.size(); i++) {
            ConflictRecord c = slice.get(i);
            rows[i + 1] = new String[]{
                    c.command(),
                    c.activeOwner(),
                    c.shadowedOwner(),
                    shortType(c.type()),
                    c.severity()
            };
        }
        int[] widths = new int[HEADERS.length];
        for (int col = 0; col < HEADERS.length; col++) {
            for (String[] row : rows) {
                widths[col] = Math.max(widths[col], row[col].length());
            }
        }

        List<String> out = new java.util.ArrayList<>();
        out.add(separator(widths));
        out.add(row(rows[0], widths));
        out.add(separator(widths));
        for (int i = 1; i < rows.length; i++) {
            out.add(row(rows[i], widths));
        }
        out.add(separator(widths));
        out.add(String.format("  page %d/%d - %d conflicts total", p, pages, conflicts.size()));
        return out;
    }

    private static String shortType(ConflictType type) {
        return switch (type) {
            case SHADOWED_PLUGIN_COMMAND -> "SHADOWED";
            case ALIAS_COLLISION -> "ALIAS";
            case VANILLA_OVERRIDE -> "VANILLA";
            case DUPLICATE_PREFIX_OR_AMBIGUOUS -> "AMBIGUOUS";
            case UNOWNED_OR_DYNAMIC -> "UNOWNED";
        };
    }

    public static String severityColor(String severity) {
        return switch (severity) {
            case "ERROR" -> "§4";
            case "WARN" -> "§e";
            default -> "§7";
        };
    }

    private static String separator(int[] widths) {
        StringBuilder sb = new StringBuilder("+");
        for (int w : widths) {
            sb.append("-".repeat(w + 2)).append("+");
        }
        return sb.toString();
    }

    private static String row(String[] cells, int[] widths) {
        StringBuilder sb = new StringBuilder("|");
        for (int i = 0; i < cells.length; i++) {
            sb.append(' ').append(pad(cells[i], widths[i])).append(" |");
        }
        return sb.toString();
    }

    private static String pad(String s, int width) {
        if (s.length() >= width) {
            return s;
        }
        return s + " ".repeat(width - s.length());
    }
}
