/*
 * SpoutBridge - Java side of spoutbridge.dll (Spout SDK, SpoutDX sender).
 * Part of Alchemy Plus (http://al.chemy.org). GPL v3.
 */
package org.alchemy.spout;

import java.io.File;

public final class SpoutBridge {

    private static boolean loaded = false;
    private static String loadError = null;

    private SpoutBridge() {
    }

    /** Load spoutbridge.dll from Alchemy's lib folder (or java.library.path). */
    public static synchronized boolean load() {
        if (loaded) {
            return true;
        }
        String[] candidates = {
            new File("lib", "spoutbridge.dll").getAbsolutePath(),
            new File(System.getProperty("user.dir"), "lib" + File.separator + "spoutbridge.dll").getAbsolutePath()
        };
        for (String path : candidates) {
            if (new File(path).isFile()) {
                try {
                    System.load(path);
                    loaded = true;
                    return true;
                } catch (Throwable t) {
                    loadError = t.toString();
                }
            }
        }
        try {
            System.loadLibrary("spoutbridge");
            loaded = true;
        } catch (Throwable t) {
            if (loadError == null) {
                loadError = "spoutbridge.dll not found in Alchemy's lib folder";
            }
        }
        return loaded;
    }

    public static String getLoadError() {
        return loadError;
    }

    /** Create a sender; returns a handle, or 0 if DirectX 11 could not start. */
    public static native long create(String senderName);

    /** Publish one frame of ARGB pixels (width*height ints). */
    public static native boolean send(long handle, int[] argb, int width, int height);

    /** Change the sender's name. */
    public static native void rename(long handle, String senderName);

    /** Release the sender and its DirectX device. */
    public static native void release(long handle);
}
