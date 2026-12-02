/*
 * SpoutBridge - Java side of spoutbridge.dll (Spout SDK, SpoutDX sender).
 * Part of Alchemy 2.0 (http://al.chemy.org). GPL v3.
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

    // ------------------------------------------------------------ receiving

    /** Create a receiver for a sender name ("" = the active sender); 0 if DirectX 11 could not start. */
    public static native long rxCreate(String senderName);

    /**
     * Receive into ARGB pixels (width*height ints).
     * @return 0 no sender, 1 new frame, 2 size changed (read rxWidth/rxHeight and call again), 3 no new frame
     */
    public static native int rxReceive(long handle, int[] argb, int width, int height);

    public static native int rxWidth(long handle);

    public static native int rxHeight(long handle);

    /** Name of the sender this receiver is connected to */
    public static native String rxSenderName(long handle);

    /** Every Spout sender running on this computer */
    public static native String[] senders(long handle);

    public static native void rxRelease(long handle);
}
