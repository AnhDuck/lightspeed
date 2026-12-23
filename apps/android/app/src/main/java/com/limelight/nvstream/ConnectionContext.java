package com.limelight.nvstream;

import com.limelight.nvstream.http.ComputerDetails;

import java.security.cert.X509Certificate;

import javax.crypto.SecretKey;

public class ConnectionContext {
    public ComputerDetails.AddressTuple serverAddress;
    public int httpsPort;
    public boolean isNvidiaServerSoftware;
    public X509Certificate serverCert;
    public StreamConfiguration streamConfig;
    public NvConnectionListener connListener;
    public SecretKey riKey;
    public int riKeyId;
    
    // This is the version quad from the appversion tag of /serverinfo
    public String serverAppVersion;
    public String serverGfeVersion;
    public int serverCodecModeSupport;

    // This is the sessionUrl0 tag from /resume and /launch
    public String rtspSessionUrl;

    // What the PC was last asked for, without the key
    public String launchRequest;

    // Set when the PC started from this already, so there's no need to describe the stream again
    public String startedWith;

    // LightSpeed hosts answer the RTSP questions in the launch reply. Null on other hosts.
    public String fastDescribe;
    public String fastPingPayload;
    public int fastConnectData;
    public int[] fastPorts; // video, control, audio
    
    public int negotiatedWidth, negotiatedHeight;
    public boolean negotiatedHdr;

    public int negotiatedRemoteStreaming;
    public int negotiatedPacketSize;

    public int videoCapabilities;
}
