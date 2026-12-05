package com.pycraft.computer;

import com.pycraft.vm.PyException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/**
 * Sandboxed per-computer filesystem rooted at plugins/PyCraft/computers/<id>/.
 */
public final class VirtualFS {

    private static final int MAX_FILE_BYTES = 64 * 1024;
    private static final int MAX_FILES = 64;
    private final Path root;

    public VirtualFS(Path root) {
        this.root = root.toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.root);
        } catch (IOException e) {
            throw new PyException("FS init error: " + e.getMessage());
        }
    }

    public Path resolveSafe(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new PyException("OSError: invalid filename");
        }
        String clean = rawName.trim().replace('\\', '/');
        if (clean.startsWith("/") || clean.contains("..")) {
            throw new PyException("OSError: path escapes sandbox");
        }
        Path target = root.resolve(clean).normalize();
        if (!target.startsWith(root)) {
            throw new PyException("OSError: path escapes sandbox");
        }
        return target;
    }

    public boolean exists(String name) {
        return Files.exists(resolveSafe(name));
    }

    public String read(String name) {
        Path p = resolveSafe(name);
        if (!Files.exists(p) && list().size() >= MAX_FILES) {
            throw new PyException("OSError: max file limit (" + MAX_FILES + ") reached");
        }
        if (!Files.exists(p) || Files.isDirectory(p)) {
            throw new PyException("FileNotFoundError: " + name);
        }
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
    }

    public void write(String name, String content) {
        if (content == null) content = "";
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) {
            throw new PyException("OSError: file exceeds 64KB limit");
        }
        Path p = resolveSafe(name);
        if (!Files.exists(p) && list().size() >= MAX_FILES) {
            throw new PyException("OSError: max file limit (" + MAX_FILES + ") reached");
        }
        try {
            if (p.getParent() != null) {
                Files.createDirectories(p.getParent());
            }
            Files.write(p, bytes);
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
    }

    public boolean delete(String name) {
        Path p = resolveSafe(name);
        if (!Files.exists(p) && list().size() >= MAX_FILES) {
            throw new PyException("OSError: max file limit (" + MAX_FILES + ") reached");
        }
        try {
            return Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
    }

    public void mkdir(String name) {
        Path p = resolveSafe(name);
        if (!Files.exists(p) && list().size() >= MAX_FILES) {
            throw new PyException("OSError: max file limit (" + MAX_FILES + ") reached");
        }
        try {
            Files.createDirectories(p);
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
    }

    public void rmdir(String name) {
        Path p = resolveSafe(name);
        if (!Files.exists(p) && list().size() >= MAX_FILES) {
            throw new PyException("OSError: max file limit (" + MAX_FILES + ") reached");
        }
        try {
            if (!Files.isDirectory(p)) {
                throw new PyException("OSError: not a directory: " + name);
            }
            Files.delete(p);
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
    }

    public List<String> list(String dir) {
        Path target = (dir == null || dir.isBlank() || dir.equals(".") || dir.equals("/")) ? root : resolveSafe(dir);
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(target)) {
            s.forEach(p -> out.add(p.getFileName().toString()));
        } catch (IOException e) {
            throw new PyException("OSError: " + e.getMessage());
        }
        Collections.sort(out);
        return out;
    }

    public List<String> list() {
        return list("");
    }
}
