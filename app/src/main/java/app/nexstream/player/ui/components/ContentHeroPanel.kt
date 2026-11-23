package app.nexstream.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun ContentHeroPanel(
    name: String?,
    posterUrl: String?,
    backdropUrl: String? = null,
    year: String? = null,
    duration: String? = null,
    genre: String? = null,
    certification: String? = null,
    rating: String? = null,
    cast: String? = null,
    director: String? = null,
    plot: String? = null,
    channelLine: String? = null,
    modifier: Modifier = Modifier
) {
    val bgColor = Color(0xFF090910)
    val hasBackdrop = !backdropUrl.isNullOrBlank()
    Box(modifier = modifier.background(bgColor)) {
        if (hasBackdrop) {
            // Wide backdrop fills the full panel (matches the detail screen look)
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(backdropUrl)
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd
            )
        } else if (!posterUrl.isNullOrBlank()) {
            // Fallback: portrait poster pinned to right edge
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(posterUrl)
                    .crossfade(false)
                    .size(300, 450)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.42f)
                    .align(Alignment.TopEnd),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )
        }
        // Gradient: left side stays dark for text readability, right fades to transparent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to bgColor,
                        0.42f to bgColor,
                        if (hasBackdrop) 0.78f to bgColor.copy(alpha = 0f)
                        else             0.72f to bgColor.copy(alpha = 0f)
                    )
                )
        )
        // Text content (left 65%)
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.65f)
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            if (!name.isNullOrBlank()) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
            }
            val metaParts = listOfNotNull(year, duration, genre?.takeIf { it.isNotBlank() })
            val hasRating = !rating.isNullOrBlank() && rating != "0" && rating != "0.0"
            if (certification != null || hasRating || metaParts.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (certification != null) {
                        Box(
                            Modifier
                                .background(Color(0xFFE53935), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(certification, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (hasRating) {
                        Box(
                            Modifier
                                .background(Color(0xFFE65100), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text("★ $rating", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            if (!channelLine.isNullOrBlank()) {
                Text(channelLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.70f))
                Spacer(Modifier.height(4.dp))
            }
            if (!cast.isNullOrBlank()) {
                Row {
                    Text("Cast  ", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f), fontWeight = FontWeight.SemiBold)
                    Text(cast, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.70f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            if (!director.isNullOrBlank()) {
                Row {
                    Text("Director  ", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f), fontWeight = FontWeight.SemiBold)
                    Text(director, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.70f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            if (!plot.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = plot,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
