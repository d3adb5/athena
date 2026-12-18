package com.limelight.stream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LaunchCurtainTest {
    private static int held(int limitS) {
        return LaunchCurtain.HELD_BACK | limitS << 8;
    }

    @Test
    public void liftsWhenTheHostShowsThePicture() {
        LaunchCurtain curtain = new LaunchCurtain();
        assertFalse(curtain.frame(held(7), 300, 1000));
        // A large frame is no reason while the host says it holds the picture back
        assertFalse(curtain.frame(held(7), 90000, 2000));
        assertTrue(curtain.frame(LaunchCurtain.SHOWN, 300, 2100));
    }

    @Test
    public void aHostThatShowsFromTheStartLiftsAtOnce() {
        assertTrue(new LaunchCurtain().frame(LaunchCurtain.SHOWN | 7 << 8, 200, 5));
    }

    @Test
    public void liftsPastTheHostsLimitWhenItsWordIsLost() {
        LaunchCurtain curtain = new LaunchCurtain();
        assertFalse(curtain.frame(held(7), 300, 1000));
        assertFalse(curtain.frame(held(7), 300, 1000 + 9999));
        assertTrue(curtain.frame(held(7), 300, 1000 + 10000));
    }

    @Test
    public void aHostWithoutALimitStillLiftsInTheEnd() {
        LaunchCurtain curtain = new LaunchCurtain();
        assertFalse(curtain.frame(held(0), 300, 0));
        assertFalse(curtain.frame(held(0), 300, 44999));
        assertTrue(curtain.frame(held(0), 300, 45000));
    }

    @Test
    public void otherHostsLiftOnARealPicture() {
        LaunchCurtain curtain = new LaunchCurtain();
        assertFalse(curtain.frame(LaunchCurtain.NONE, 400, 0));
        assertFalse(curtain.frame(LaunchCurtain.NONE, 5999, 20000));
        assertTrue(curtain.frame(LaunchCurtain.NONE, 6000, 20001));
        LaunchCurtain dark = new LaunchCurtain();
        assertFalse(dark.frame(LaunchCurtain.NONE, 400, 0));
        assertTrue(dark.frame(LaunchCurtain.NONE, 400, 45000));
    }
}
