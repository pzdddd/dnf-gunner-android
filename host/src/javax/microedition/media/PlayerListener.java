package javax.microedition.media;

public interface PlayerListener {
    String STARTED = "started";
    String STOPPED = "stopped";
    String STOPPED_AT_TIME = "stoppedAtTime";
    String END_OF_MEDIA = "endOfMedia";
    String DURATION_UPDATED = "durationUpdated";
    String DEVICE_UNAVAILABLE = "deviceUnavailable";
    String BUFFERING_STARTED = "bufferingStarted";
    String BUFFERING_STOPPED = "bufferingStopped";
    String ERROR = "error";
    String VOLUME_CHANGED = "volumeChanged";
    String SIZE_CHANGED = "sizeChanged";
    String RECORD_STARTED = "recordStarted";
    String RECORD_STOPPED = "recordStopped";
    String RECORD_ERROR = "recordError";

    void playerUpdate(Player player, String event, Object eventData);
}
