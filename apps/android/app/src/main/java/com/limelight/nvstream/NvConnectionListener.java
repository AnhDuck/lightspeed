package com.limelight.nvstream;

public interface NvConnectionListener {
    void stageStarting(String stage);
    /** The PC isn't answering, so it is being woken and tried again. */
    void wakingPc();
    void stageComplete(String stage);
    boolean stageFailed(String stage, int portFlags, int errorCode);
    
    void connectionStarted();
    void connectionTerminated(int errorCode);
    void connectionStatusUpdate(int connectionStatus);
    
    void displayMessage(String message);
    void displayTransientMessage(String message);

    void rumble(short controllerNumber, short lowFreqMotor, short highFreqMotor);
    void rumbleTriggers(short controllerNumber, short leftTrigger, short rightTrigger);

    void setHdrMode(boolean enabled, byte[] hdrMetadata);

    void setMotionEventState(short controllerNumber, byte motionType, short reportRateHz);

    void setControllerLED(short controllerNumber, byte r, byte g, byte b);

    /** Called from the network thread, up to 60 times a second while things move on the PC. */
    void focusViewChanged(FocusView view);

    /** @param showing place in the list of the monitor being streamed, or negative if unknown */
    void monitorsChanged(java.util.List<String> names, int showing, int width, int height);
}
