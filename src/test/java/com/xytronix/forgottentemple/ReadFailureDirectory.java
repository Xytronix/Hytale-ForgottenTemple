package com.xytronix.forgottentemple;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessMode;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.Map;
import java.util.Set;

final class ReadFailureDirectory extends FileSystemProvider {
    private final Path config;
    private String replacement;

    ReadFailureDirectory(Path config, String replacement) {
        this.config = config;
        this.replacement = replacement;
    }

    Path directory() {
        return wrap(config.getParent());
    }

    private Path wrap(Path path) {
        return (Path) Proxy.newProxyInstance(Path.class.getClassLoader(), new Class<?>[] {Path.class}, (proxy, method, args) -> {
            if (method.getName().equals("getFileSystem")) {
                return fileSystem;
            }
            try {
                Object value = method.invoke(path, args);
                return value instanceof Path child ? wrap(child) : value;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    @Override
    public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs)
            throws IOException {
        Path actual = Path.of(path.toString());
        if (actual.equals(config) && replacement != null) {
            Files.writeString(config, replacement);
            replacement = null;
            throw new IOException("Read interrupted by replacement");
        }
        return Files.newByteChannel(actual, options, attrs);
    }

    @Override
    public void copy(Path from, Path to, CopyOption... options) throws IOException {
        Files.copy(Path.of(from.toString()), Path.of(to.toString()), options);
    }

    @Override
    public void createDirectory(Path path, FileAttribute<?>... attrs) throws IOException {
        Files.createDirectory(Path.of(path.toString()), attrs);
    }

    @Override
    public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options)
            throws IOException {
        return Files.readAttributes(Path.of(path.toString()), type, options);
    }

    private final FileSystem fileSystem = new FileSystem() {
        public FileSystemProvider provider() { return ReadFailureDirectory.this; }
        public boolean isOpen() { return true; }
        public boolean isReadOnly() { return false; }
        public String getSeparator() { return "/"; }
        public Path getPath(String first, String... more) { return wrap(Path.of(first, more)); }
        public Iterable<Path> getRootDirectories() { throw new UnsupportedOperationException(); }
        public Iterable<FileStore> getFileStores() { throw new UnsupportedOperationException(); }
        public Set<String> supportedFileAttributeViews() { throw new UnsupportedOperationException(); }
        public PathMatcher getPathMatcher(String syntax) { throw new UnsupportedOperationException(); }
        public UserPrincipalLookupService getUserPrincipalLookupService() { throw new UnsupportedOperationException(); }
        public WatchService newWatchService() { throw new UnsupportedOperationException(); }
        public void close() { throw new UnsupportedOperationException(); }
    };

    public String getScheme() { return "read-failure"; }
    public FileSystem getFileSystem(URI uri) { return fileSystem; }
    public FileSystem newFileSystem(URI uri, Map<String, ?> env) { throw new UnsupportedOperationException(); }
    public Path getPath(URI uri) { throw new UnsupportedOperationException(); }
    public DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) { throw new UnsupportedOperationException(); }
    public void delete(Path path) { throw new UnsupportedOperationException(); }
    public void move(Path from, Path to, CopyOption... options) { throw new UnsupportedOperationException(); }
    public boolean isSameFile(Path a, Path b) { throw new UnsupportedOperationException(); }
    public boolean isHidden(Path path) { throw new UnsupportedOperationException(); }
    public FileStore getFileStore(Path path) { throw new UnsupportedOperationException(); }
    public void checkAccess(Path path, AccessMode... modes) { throw new UnsupportedOperationException(); }
    public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) { throw new UnsupportedOperationException(); }
    public Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) { throw new UnsupportedOperationException(); }
    public void setAttribute(Path path, String key, Object value, LinkOption... options) { throw new UnsupportedOperationException(); }
}
