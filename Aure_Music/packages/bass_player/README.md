# ExoPlayer playback for AureMedia

Android playback uses the media3 ExoPlayer engine (fongmi fork, same as the
AureMedia host app). Online playback keeps the direct stream with per-source
HTTP headers (Referer/User-Agent from lx music sources).

GrooveShift smart transition (spectral analysis / seamless crossfade) is a
BASS-only feature; the ExoPlayer backend stores its configuration but does not
apply it yet (planned as an AudioProcessor in a later phase).

The Dart controller (`bass_player.dart`) keeps the same public API; only the
native backend (MethodChannel `com.auremedia.music/bass_player/{methods,events}`)
was replaced from BASS to ExoPlayer.
