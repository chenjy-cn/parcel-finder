package com.example.parcelfinder.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Small shared visual vocabulary. Alpha is applied to surfaces, never to target text. */
internal object ParcelStyle {
    val Brand = Color(0xFF6752A3)
    val BrandOnDark = Color(0xFFD0BFFF)
    val Page = Color(0xFFF7F7FA)
    val Ink = Color(0xFF20232B)
    val SecondaryInk = Color(0xFF555C69)
    val Outline = Color(0xFFD5D8E0)
    val OverlayBase = Color(0xFF20252E)
    const val TopOpacity = 0.88f
    const val PanelOpacity = 0.92f
    val TopSurface = OverlayBase.copy(alpha = TopOpacity)
    val PanelSurface = OverlayBase.copy(alpha = PanelOpacity)
    val OnOverlay = Color(0xFFF5F6FA)
    val OverlaySecondary = Color(0xFFCCD1DB)
    val OverlayOutline = Color(0xFF647185)
    val SearchingSurface = Color(0xFF333B48)
    val FoundSurface = Color(0xFF293E38)
    val FoundOnDark = Color(0xFFADE0C3)
    val FoundOnLight = Color(0xFF266345)
    val WarningOnDark = Color(0xFFF0CA80)
    val WarningOnLight = Color(0xFF795100)
    val ErrorOnDark = Color(0xFFFFB4AB)

    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val PageMargin = 24.dp
    val TouchSize = 48.dp
    val ActionHeight = 52.dp
    val TagShape = RoundedCornerShape(8.dp)
    val ControlShape = RoundedCornerShape(12.dp)
    val PanelShape = RoundedCornerShape(20.dp)
    val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val CameraHeaderShape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)

    val PageTitle = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val CameraTitle = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
    val TargetCode = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum", letterSpacing = 0.sp)
    val Shelf = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
}
