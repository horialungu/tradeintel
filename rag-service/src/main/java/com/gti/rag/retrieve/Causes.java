package com.gti.rag.retrieve;

/** Gives the deepest error message, because LLM client exceptions wrap the real reason several levels down. */
final class Causes {

    private Causes() {
    }

    static String root(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String m = cur.getMessage();
        return cur.getClass().getSimpleName() + (m == null ? "" : ": " + (m.length() > 300 ? m.substring(0, 300) : m));
    }
}