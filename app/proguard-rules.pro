# Component classes are referenced from the manifest and must survive shrinking.
-keep class io.github.mrpixoff.keepawake.** extends android.app.Service { *; }
-keep class io.github.mrpixoff.keepawake.** extends android.service.quicksettings.TileService { *; }
-keep class io.github.mrpixoff.keepawake.** extends android.content.BroadcastReceiver { *; }
