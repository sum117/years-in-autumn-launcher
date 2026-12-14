package yia.launch;

@FunctionalInterface
interface Progress {
    /** A negative total means this stage has no measurable denominator. */
    void show(String phase, String detail, long completed, long total);
    default void stage(String phase, String detail) {
        show(phase, detail, 0, -1);
    }
}
