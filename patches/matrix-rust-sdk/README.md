# Matrix Rust SDK patches

The Android dependency `org.matrix.rustcomponents:sdk-android:26.12.02` was produced by Kotlin SDK release `sdk-v26.12.02` at commit `7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e`. That release pins Rust SDK commit `058d6ce64b4cfa815fc7e4074392243108f5e5a3`. [Kotlin SDK release commit](https://github.com/matrix-org/matrix-rust-components-kotlin/commit/7efd66f9a3ecbf5b1ac63c41a898fa1db2bd216e)

Apply `favourite-order.patch` from the root of a clean Rust SDK checkout at that revision using `git apply /path/to/favourite-order.patch`. It exposes the standard Matrix favourite order through the existing room info binding and reads it from cached room account data. It requires a rebuild of both the native library and the generated Kotlin binding. The app still uses the upstream artifact until that rebuild and the Kotlin room-list integration are ready.
