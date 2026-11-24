package app.nexstream.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ContentHeroPanel(
    name: String?,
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
    Column(
        modifier = modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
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
