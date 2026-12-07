package com.movement.trajectory.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.preference.PreferenceManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.movement.trajectory.R
import com.movement.trajectory.data.model.TrackPoint
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun TrackMapCanvas(
    points: List<TrackPoint>,
    selectedPoint: TrackPoint?,
    onPointSelected: (TrackPoint?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    remember {
        Configuration.getInstance().load(context, PreferenceManager.getDefaultSharedPreferences(context))
        Configuration.getInstance().userAgentValue = context.packageName
    }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Map,
                    contentDescription = context.getString(R.string.no_data),
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = context.getString(R.string.no_track_records),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = context.getString(R.string.no_track_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(15.0)
                    }
                },
                update = { mapView ->
                    mapView.overlays.clear()

                    // Add click listener for map blank space
                    val mapEventsReceiver = object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            onPointSelected(null)
                            return false
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean = false
                    }
                    mapView.overlays.add(MapEventsOverlay(mapEventsReceiver))

                    val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }

                    // Draw polyline if >= 2 points
                    if (geoPoints.size >= 2) {
                        val polyline = Polyline(mapView).apply {
                            setPoints(geoPoints)
                            outlinePaint.color = AndroidColor.parseColor("#6366F1")
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        mapView.overlays.add(polyline)
                    }

                    // Add markers
                    points.forEachIndexed { index, point ->
                        val geoPoint = GeoPoint(point.latitude, point.longitude)
                        val marker = Marker(mapView).apply {
                            position = geoPoint
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

                            val colorHex = when (index) {
                                0 -> "#10B981" // Start point: Green
                                points.lastIndex -> "#EF4444" // End point: Red
                                else -> "#3B82F6" // Waypoint: Blue
                            }

                            val label = when (index) {
                                0 -> "${context.getString(R.string.point_start)}: ${point.address}"
                                points.lastIndex -> "${context.getString(R.string.point_end)}: ${point.address}"
                                else -> context.getString(R.string.point_waypoint_simple_format, index + 1, point.address)
                            }

                            title = label

                            // Custom colored circle icon
                            val drawable = ShapeDrawable(OvalShape()).apply {
                                intrinsicWidth = 40
                                intrinsicHeight = 40
                                paint.color = AndroidColor.parseColor(colorHex)
                            }
                            icon = drawable

                            setOnMarkerClickListener { _, _ ->
                                onPointSelected(point)
                                true
                            }
                        }

                        mapView.overlays.add(marker)
                    }

                    // Camera view adjustment
                    if (geoPoints.size == 1) {
                        mapView.controller.setZoom(16.5)
                        mapView.controller.setCenter(geoPoints[0])
                    } else if (geoPoints.size >= 2) {
                        try {
                            val boundingBox = BoundingBox.fromGeoPoints(geoPoints)
                            mapView.post {
                                mapView.zoomToBoundingBox(boundingBox, true, 120)
                            }
                        } catch (e: Exception) {
                            mapView.controller.setCenter(geoPoints.last())
                        }
                    }

                    mapView.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
