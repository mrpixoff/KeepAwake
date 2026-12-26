package io.github.mrpixoff.keepawake.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.widget.ImageView
import androidx.annotation.AttrRes
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import io.github.mrpixoff.keepawake.R
import io.github.mrpixoff.keepawake.util.Permissions

internal fun Context.themeColor(@AttrRes attr: Int): Int =
    MaterialColors.getColor(this, attr, Color.BLACK)

internal fun ImageView.renderPermissionIcon(granted: Boolean) {
    setImageResource(if (granted) R.drawable.ic_check else R.drawable.ic_circle_outline)
    imageTintList = ColorStateList.valueOf(
        context.themeColor(
            if (granted) AppCompatR.attr.colorPrimary else MaterialR.attr.colorOnSurfaceVariant
        )
    )
}

internal fun Activity.requestNotificationsAccess(requestCode: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !Permissions.hasNotificationPermission(this)
    ) {
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), requestCode)
    } else {
        startActivity(Permissions.appDetailsIntent(this))
    }
}
