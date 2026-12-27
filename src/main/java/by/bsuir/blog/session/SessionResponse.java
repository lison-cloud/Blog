package by.bsuir.blog.session;

import java.io.IOException;
import java.io.PrintWriter;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

import by.bsuir.blog.service.exception.SessionServiceException;

/**
 * The response as the application sees it: before anything can reach the browser (a redirect, an
 * error, a flush, or the first byte of the body written after a change of the session), it has the
 * {@link SessionState} write the session and set its cookie. So the browser never follows a redirect,
 * or reads a page, before the session it relies on is in the store, where any instance finds it.
 */
public final class SessionResponse
        extends HttpServletResponseWrapper {

    private final SessionState state;
    private PrintWriter writer;
    private ServletOutputStream stream;

    public SessionResponse(HttpServletResponse response, SessionState state) {
        super(response);
        this.state = state;
    }

    /** Writes the session if it changed; the commit that follows may then go out */
    private void beforeCommit() throws IOException {
        try {
            this.state.flush((HttpServletResponse) getResponse(), false);
        } catch (SessionServiceException e) {
            throw new IOException("Cannot write the session", e);
        }
    }

    /** Before body output: writes the session only if it changed since the last write */
    private void beforeOutput() {
        if (this.state.isDirty()) {
            try {
                this.state.flush((HttpServletResponse) getResponse(), false);
            } catch (SessionServiceException e) {
                throw new SessionStoreException("Cannot write the session", e);
            }
        }
    }

    @Override
    public void sendRedirect(String location) throws IOException {
        beforeCommit();
        super.sendRedirect(location);
    }

    @Override
    public void sendRedirect(String location, int sc) throws IOException {
        beforeCommit();
        super.sendRedirect(location, sc);
    }

    @Override
    public void sendRedirect(String location, boolean clearBuffer) throws IOException {
        beforeCommit();
        super.sendRedirect(location, clearBuffer);
    }

    @Override
    public void sendRedirect(String location, int sc, boolean clearBuffer) throws IOException {
        beforeCommit();
        super.sendRedirect(location, sc, clearBuffer);
    }

    @Override
    public void sendError(int sc) throws IOException {
        beforeCommit();
        super.sendError(sc);
    }

    @Override
    public void sendError(int sc, String msg) throws IOException {
        beforeCommit();
        super.sendError(sc, msg);
    }

    @Override
    public void flushBuffer() throws IOException {
        beforeCommit();
        super.flushBuffer();
    }

    @Override
    public PrintWriter getWriter() throws IOException {
        if (this.writer == null) {
            this.writer = new Writer(super.getWriter());
        }
        return this.writer;
    }

    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        if (this.stream == null) {
            this.stream = new Stream(super.getOutputStream());
        }
        return this.stream;
    }

    /**
     * The body's writer; every write goes through one of the three {@code write} methods (print,
     * printf and append included), and a line break alone commits nothing
     */
    private final class Writer
            extends PrintWriter {

        Writer(PrintWriter out) {
            super(out);
        }

        @Override
        public void write(int c) {
            beforeOutput();
            super.write(c);
        }

        @Override
        public void write(char[] buf, int off, int len) {
            beforeOutput();
            super.write(buf, off, len);
        }

        @Override
        public void write(String s, int off, int len) {
            beforeOutput();
            super.write(s, off, len);
        }

        @Override
        public void flush() {
            beforeOutput();
            super.flush();
        }

        @Override
        public void close() {
            beforeOutput();
            super.close();
        }
    }

    private final class Stream
            extends ServletOutputStream {

        private final ServletOutputStream out;

        Stream(ServletOutputStream out) {
            this.out = out;
        }

        @Override
        public void write(int b) throws IOException {
            beforeOutput();
            this.out.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            beforeOutput();
            this.out.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            beforeOutput();
            this.out.flush();
        }

        @Override
        public void close() throws IOException {
            beforeOutput();
            this.out.close();
        }

        @Override
        public boolean isReady() {
            return this.out.isReady();
        }

        @Override
        public void setWriteListener(WriteListener listener) {
            this.out.setWriteListener(listener);
        }
    }
}
