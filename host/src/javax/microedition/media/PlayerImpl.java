package javax.microedition.media;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Player 实现：把 MIDI/音频流落盘后用 Android MediaPlayer 播放。 */
public final class PlayerImpl implements Player {
    android.media.MediaPlayer mp;
    PlayerListener listener;
    int state = UNREALIZED;
    int loopCount = 1;
    boolean pausedByLifecycle = false;
    final File tempFile;

    public PlayerImpl(InputStream is, String type) throws MediaException {
        File dir = new File(com.yg.dnfgunner.MainActivity.instance.getCacheDir(), "snd");
        dir.mkdirs();
        String ext = (type != null && type.contains("midi")) ? ".mid" : ".aud";
        tempFile = new File(dir, "p" + System.nanoTime() + ext);
        int total = 0;
        try {
            FileOutputStream out = new FileOutputStream(tempFile);
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) { out.write(buf, 0, n); total += n; }
            out.close();
            is.close();
        } catch (Exception e) {
            com.yg.dnfgunner.Dbg.log("AUDIO write FAIL " + e);
            throw new MediaException(e.toString());
        }
    }

    public synchronized void pauseForLifecycle() {
        try {
            if (mp != null && mp.isPlaying()) {
                mp.pause();
                pausedByLifecycle = true;
            }
        } catch (Throwable ignored) {
        }
    }

    public synchronized void resumeForLifecycle() {
        try {
            if (pausedByLifecycle && mp != null && state == STARTED) {
                mp.start();
            }
        } catch (Throwable ignored) {
        }
        pausedByLifecycle = false;
    }

    public void realize() throws MediaException {
        if (state >= REALIZED) return;
        try {
            mp = new android.media.MediaPlayer();
            java.io.FileInputStream in = new java.io.FileInputStream(tempFile);
            mp.setDataSource(in.getFD());
            in.close();
            state = REALIZED;
        } catch (Exception e) {
            com.yg.dnfgunner.Dbg.log("AUDIO realize FAIL " + e);
            throw new MediaException(e.toString());
        }
    }

    public void prefetch() throws MediaException {
        if (state < REALIZED) realize();
        try {
            mp.prepare();
            state = PREFETCHED;
        } catch (Exception e) {
            com.yg.dnfgunner.Dbg.log("AUDIO prefetch FAIL " + e);
            throw new MediaException(e.toString());
        }
    }

    public synchronized void start() throws MediaException {
        try {
            if (state < PREFETCHED) prefetch();
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                public void onCompletion(android.media.MediaPlayer m) {
                    if (listener != null) listener.playerUpdate(PlayerImpl.this, PlayerListener.END_OF_MEDIA, null);
                }
            });
            if (loopCount < 0) mp.setLooping(true);
            pausedByLifecycle = false;
            mp.start();
            state = STARTED;
            if (listener != null) listener.playerUpdate(this, PlayerListener.STARTED, null);
        } catch (MediaException e) {
            throw e;
        } catch (Exception e) {
            com.yg.dnfgunner.Dbg.log("AUDIO start FAIL " + e);
            throw new MediaException(e.toString());
        }
    }

    public synchronized void stop() throws MediaException {
        try {
            pausedByLifecycle = false;
            if (mp != null && mp.isPlaying()) mp.pause();
            if (mp != null) { try { mp.seekTo(0); } catch (Throwable ignored) {} }
            if (state == STARTED && listener != null) listener.playerUpdate(this, PlayerListener.STOPPED, null);
            state = PREFETCHED;
        } catch (Exception e) {
            throw new MediaException(e.toString());
        }
    }

    public synchronized void deallocate() {
        pausedByLifecycle = false;
        try {
            if (mp != null) {
                mp.stop();
                mp.release();
            }
        } catch (Throwable ignored) {
        }
        mp = null;
        state = UNREALIZED;
    }

    public void close() {
        deallocate();
        state = CLOSED;
        tempFile.delete();
        Manager.unregister(this);
    }

    public void setLoopCount(int count) {
        loopCount = count;
        if (mp != null) mp.setLooping(count < 0);
    }

    public void addPlayerListener(PlayerListener l) {
        listener = l;
    }

    public void removePlayerListener(PlayerListener l) {
        if (listener == l) listener = null;
    }

    public int getState() {
        return state;
    }

    public long getMediaTime() {
        try {
            return mp != null ? mp.getCurrentPosition() * 1000L : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    public long setMediaTime(long now) throws MediaException {
        try {
            if (mp != null) mp.seekTo((int) (now / 1000));
        } catch (Throwable ignored) {
        }
        return now;
    }

    public String getContentType() {
        return "audio/midi";
    }

    public javax.microedition.media.Control getControl(String controlType) {
        return null;
    }

    public javax.microedition.media.Control[] getControls() {
        return new javax.microedition.media.Control[0];
    }

    public String[] getControlTypes() {
        return new String[0];
    }
}
