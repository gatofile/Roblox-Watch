package com.robloxwatch.alert;

final class WatchState {
    static final int UNKNOWN = -1;
    static final int IN_GAME = 2;

    boolean wasPlaying;

    WatchState(boolean wasPlaying) {
        this.wasPlaying = wasPlaying;
    }

    boolean observe(int presence) {
        if (presence == IN_GAME) {
            wasPlaying = true;
        } else if (presence == 0 || presence == 1 || presence == 3) {
            boolean left = wasPlaying;
            wasPlaying = false;
            return left;
        }
        return false;
    }
}
