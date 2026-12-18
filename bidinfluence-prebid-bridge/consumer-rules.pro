# R8 Full Mode: publishers construct these handlers by name.
-keep class com.bidinfluence.prebid.BidinfluencePrebidBannerEventHandler { <init>(...); }
-keep class com.bidinfluence.prebid.BidinfluencePrebidInterstitialEventHandler { <init>(...); }

# Prebid calls the handler through these interfaces. Do not shrink the methods.
-keepclassmembers class com.bidinfluence.prebid.BidinfluencePrebidBannerEventHandler {
    public void setBannerEventListener(...);
    public void requestAdWithBid(...);
    public void trackImpression();
    public void destroy();
    public org.prebid.mobile.AdSize[] getAdSizeArray();
}
-keepclassmembers class com.bidinfluence.prebid.BidinfluencePrebidInterstitialEventHandler {
    public void setInterstitialEventListener(...);
    public void requestAdWithBid(...);
    public void show();
    public void trackImpression();
    public void destroy();
}
