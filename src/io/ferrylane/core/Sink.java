package io.ferrylane.core;

import java.io.IOException;
import java.io.OutputStream;

public interface Sink {
    interface Target {
        OutputStream stream() throws IOException;
        void commit() throws IOException;
        void abort();
        default String savedName() { return null; }
        default Item share() { return null; }
    }

    Target create(String safeName, String mime) throws IOException;
}
