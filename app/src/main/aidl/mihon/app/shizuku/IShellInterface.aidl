package mihon.app.shizuku;

interface IShellInterface {
    // KMK -->
    void install(in AssetFileDescriptor apk, String token) = 1;
    // KMK <--

    void destroy() = 16777114;
}
