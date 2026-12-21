package dev.hitsparks;

public interface ImpactState {
    GeoRig.Hit hitsparks$geo();
    void hitsparks$geo(GeoRig.Hit hit);
    float hitsparks$age();
    Strike hitsparks$strike();
    boolean hitsparks$custom();
    void hitsparks$set(float ticks, Strike strike, boolean custom);
}
