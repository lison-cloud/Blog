package by.bsuir.blog.migrate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One migration script: {@code V001__schema.sql} is version 1, description "schema". The number has
 * exactly three digits, so the scripts sort by name as by number (the development database's
 * {@code docker-init.sh} relies on it); the description is letters, digits and underscores, which
 * stand for spaces.
 *
 * @param version     the script's number, from 1
 * @param description the rest of the name, underscores as spaces
 * @param fileName    e.g. {@code V001__schema.sql}
 * @param sql         the script's text
 * @param checksum    SHA-256 of the text without carriage returns, in lower-case hexadecimal, so a
 *                    checkout with Windows line endings has the same checksum
 */
public record MigrationScript(int version, String description, String fileName, String sql, String checksum) {

    private static final Pattern NAME = Pattern.compile("V(\\d{3})__([A-Za-z0-9]+(?:_[A-Za-z0-9]+)*)\\.sql");

    public MigrationScript {
        Objects.requireNonNull(description);
        Objects.requireNonNull(fileName);
        Objects.requireNonNull(sql);
        Objects.requireNonNull(checksum);
    }

    /**
     * @throws IllegalArgumentException if the name is not {@code Vnnn__words.sql} or the number is 0
     */
    public static MigrationScript of(String fileName, String sql) {
        Matcher name = NAME.matcher(fileName);
        if (!name.matches()) {
            throw new IllegalArgumentException("not a migration script name (V001__words_like_this.sql): " + fileName);
        }
        int version = Integer.parseInt(name.group(1));
        if (version == 0) {
            throw new IllegalArgumentException("migration numbers start at V001: " + fileName);
        }
        return new MigrationScript(version, name.group(2).replace('_', ' '), fileName, sql, checksum(sql));
    }

    public static String checksum(String sql) {
        try {
            byte[] bytes = sql.replace("\r", "").getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            // every Java platform has SHA-256
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String toString() {
        return this.fileName;
    }

}
