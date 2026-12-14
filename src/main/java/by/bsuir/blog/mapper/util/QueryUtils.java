package by.bsuir.blog.mapper.util;

import by.bsuir.blog.mapper.Table;

public class QueryUtils {
    
    public static String cols(Table table){
        StringBuilder cols = new StringBuilder();
        table.columns().stream().forEach(
            c -> cols.append(c).append(",")
        );
        cols.deleteCharAt(cols.length()-1);
        return cols.toString();
    }

    public static String vals(Table table) {
        StringBuilder vals = new StringBuilder();
        for (int i = 0; i < table.columns().size(); i++) {
            vals.append("?,");
        }
        vals.deleteCharAt(vals.length()-1);
        return vals.toString();
    }

    /**
     * A LIKE pattern that matches any value containing {@code text} as typed: {@code \}, {@code %}
     * and {@code _} in the text are escaped with a backslash, LIKE's default escape character in
     * MySQL, so they match only themselves, and the result is wrapped in {@code %}. Use it as a
     * parameter value, never in the SQL text, with no ESCAPE clause (or one that names the backslash).
     */
    public static String containing(String text) {
        StringBuilder pattern = new StringBuilder(text.length() + 8).append('%');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' || c == '%' || c == '_') {
                pattern.append('\\');
            }
            pattern.append(c);
        }
        return pattern.append('%').toString();
    }

}
