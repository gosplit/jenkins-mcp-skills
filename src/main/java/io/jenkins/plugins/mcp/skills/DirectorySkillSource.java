package io.jenkins.plugins.mcp.skills;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Skills stored as directories on the controller: every {@code <dir>/SKILL.md} below the root is a skill
 * whose path is the directory's path relative to the root, for example
 * {@code <root>/acme/billing/refunds/SKILL.md} becomes {@code acme/billing/refunds}.
 *
 * <p>Symbolic links are never followed. Unreadable or invalid skills are skipped with a warning so one bad
 * file does not hide the others.
 */
final class DirectorySkillSource {

    private static final Logger LOGGER = Logger.getLogger(DirectorySkillSource.class.getName());

    static final int MAX_DEPTH = 8;
    static final int MAX_SKILLS = 500;
    static final long MAX_FILE_BYTES = 1024 * 1024;

    private final Path root;

    DirectorySkillSource(Path root) {
        this.root = root;
    }

    String describe() {
        return "directory " + root;
    }

    /** Reads the skills currently on disk; never throws for a single bad skill. */
    List<SkillEntry> load() {
        List<SkillEntry> entries = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            LOGGER.log(Level.WARNING, "Skill directory {0} does not exist or is not a directory", root);
            return entries;
        }
        try {
            Files.walkFileTree(root, java.util.Set.of(), MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (!SkillPath.SKILL_FILE.equals(String.valueOf(file.getFileName()))) {
                        return FileVisitResult.CONTINUE;
                    }
                    if (entries.size() >= MAX_SKILLS) {
                        LOGGER.log(Level.WARNING, "Skill directory {0} has more than {1} skills; ignoring the rest",
                                new Object[] {root, MAX_SKILLS});
                        return FileVisitResult.TERMINATE;
                    }
                    readSkill(file, attrs, entries);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    LOGGER.log(Level.WARNING, "Cannot read " + file, exc);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot scan skill directory " + root, e);
        }
        return entries;
    }

    private void readSkill(Path file, BasicFileAttributes attrs, List<SkillEntry> entries) {
        Path dir = file.getParent();
        if (dir == null || dir.equals(root)) {
            LOGGER.log(Level.WARNING, "Ignoring {0}: a skill must be in a subdirectory of the skill directory", file);
            return;
        }
        if (!attrs.isRegularFile()) {
            LOGGER.log(Level.WARNING, "Ignoring {0}: not a regular file (symbolic links are not followed)", file);
            return;
        }
        if (attrs.size() > MAX_FILE_BYTES) {
            LOGGER.log(Level.WARNING, "Ignoring {0}: larger than {1} bytes", new Object[] {file, MAX_FILE_BYTES});
            return;
        }
        String path = toSkillPath(dir);
        try {
            byte[] bytes = Files.readAllBytes(file);
            String content = StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes))
                    .toString();
            entries.add(SkillEntry.of(path, content));
        } catch (SkillValidationException e) {
            LOGGER.log(Level.WARNING, "Ignoring {0}: {1}", new Object[] {file, e.getMessage()});
        } catch (CharacterCodingException e) {
            LOGGER.log(Level.WARNING, "Ignoring {0}: not valid UTF-8", file);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Cannot read " + file, e);
        }
    }

    private String toSkillPath(Path dir) {
        StringBuilder sb = new StringBuilder();
        for (Path segment : root.relativize(dir)) {
            if (sb.length() > 0) {
                sb.append('/');
            }
            sb.append(segment);
        }
        return sb.toString();
    }
}
