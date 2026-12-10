# Result music during an Android audio interruption

An Arcade or battle result may occur while a competing Android audio client
temporarily owns focus. The current result cue waits for that same focus
request to receive gain. It starts once and the game soundtrack does not
restart after it completes.

No cue is queued if the request is denied or audio is disabled or suspended.
Leaving the result, muting audio, pausing/backgrounding, releasing the player,
or permanent focus loss discards the old cue. An earlier focus token cannot
bring it back. Gameplay samples, timing, gains, assets and rendering are not
changed.
