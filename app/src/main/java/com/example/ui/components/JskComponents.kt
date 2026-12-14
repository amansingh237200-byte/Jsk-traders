package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.StockStatus
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberContainer
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusCrimsonContainer
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusEmeraldContainer
import com.example.ui.theme.StatusIndigo
import com.example.ui.theme.StatusIndigoContainer
import com.example.ui.theme.StatusPurple
import com.example.ui.theme.StatusPurpleContainer
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

fun formatInr(amount: Double): String {
  val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  format.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
  return format.format(amount)
}

fun formatOrderDate(timestamp: Timestamp?): String {
  val date = timestamp?.toDate() ?: return "Just now"
  return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
}

fun resolveProductDrawable(imageKey: String, category: String): Int {
  return when (imageKey.lowercase()) {
    "hardware" -> R.drawable.img_cat_hardware_1797262553582
    "electrical" -> R.drawable.img_cat_electrical_1797262554141
    "packaging" -> R.drawable.img_cat_packaging_1797262554940
    "supplies" -> R.drawable.img_hero_warehouse_1797262554611
    else -> when (category.lowercase()) {
      "electrical" -> R.drawable.img_cat_electrical_1797262554141
      "packaging" -> R.drawable.img_cat_packaging_1797262554940
      "supplies" -> R.drawable.img_hero_warehouse_1797262554611
      else -> R.drawable.img_cat_hardware_1797262553582
    }
  }
}

@Composable
fun ProductThumbnail(
  product: Product,
  modifier: Modifier = Modifier,
) {
  val fallbackRes = resolveProductDrawable(product.imageKey, product.category)
  Box(
    modifier = modifier
      .clip(MaterialTheme.shapes.medium)
      .background(MaterialTheme.colorScheme.surfaceVariant),
  ) {
    if (!product.imageUrl.isNullOrBlank()) {
      AsyncImage(
        model = product.imageUrl,
        contentDescription = product.name,
        placeholder = painterResource(id = fallbackRes),
        error = painterResource(id = fallbackRes),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Image(
        painter = painterResource(id = fallbackRes),
        contentDescription = product.name,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@Composable
fun StockAvailabilityBadge(
  product: Product,
  modifier: Modifier = Modifier,
) {
  val (bg, fg, icon, text) = when (product.stockStatus) {
    StockStatus.IN_STOCK -> Quad(
      StatusEmeraldContainer,
      StatusEmerald,
      Icons.Filled.CheckCircle,
      "In Stock · ${product.stockQty}",
    )
    StockStatus.LOW_STOCK -> Quad(
      StatusAmberContainer,
      StatusAmber,
      Icons.Filled.WarningAmber,
      "Low Stock · ${product.stockQty} left",
    )
    StockStatus.OUT_OF_STOCK -> Quad(
      StatusCrimsonContainer,
      StatusCrimson,
      Icons.Filled.ErrorOutline,
      "Out of Stock",
    )
  }

  Surface(
    color = bg,
    shape = RoundedCornerShape(50),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun OrderStatusBadge(
  status: OrderStatus,
  modifier: Modifier = Modifier,
) {
  val (bg, fg, icon) = when (status) {
    OrderStatus.PENDING -> Triple(StatusAmberContainer, StatusAmber, Icons.Filled.HourglassTop)
    OrderStatus.CONFIRMED -> Triple(StatusIndigoContainer, StatusIndigo, Icons.Filled.TaskAlt)
    OrderStatus.PACKED -> Triple(StatusPurpleContainer, StatusPurple, Icons.Filled.Inventory2)
    OrderStatus.SHIPPED -> Triple(StatusIndigoContainer, StatusIndigo, Icons.Filled.LocalShipping)
    OrderStatus.DELIVERED -> Triple(StatusEmeraldContainer, StatusEmerald, Icons.Filled.CheckCircle)
    OrderStatus.CANCELLED -> Triple(StatusCrimsonContainer, StatusCrimson, Icons.Filled.Cancel)
  }

  Surface(
    color = bg,
    shape = RoundedCornerShape(50),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = status.label,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
      )
    }
  }
}

@Composable
fun OrderProgressTimeline(
  status: OrderStatus,
  modifier: Modifier = Modifier,
) {
  if (status == OrderStatus.CANCELLED) return
  val steps = listOf(
    OrderStatus.PENDING,
    OrderStatus.CONFIRMED,
    OrderStatus.PACKED,
    OrderStatus.SHIPPED,
    OrderStatus.DELIVERED,
  )
  val activeIndex = status.stepIndex

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      steps.forEachIndexed { idx, step ->
        val completed = idx <= activeIndex
        val dotColor = if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        Box(
          modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(dotColor),
          contentAlignment = Alignment.Center,
        ) {
          if (completed) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(Color.White)
            )
          }
        }
        if (idx < steps.lastIndex) {
          val lineColor = if (idx < activeIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
          Box(
            modifier = Modifier
              .weight(1f)
              .height(3.dp)
              .background(lineColor)
          )
        }
      }
    }
    Spacer(Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      steps.forEachIndexed { idx, step ->
        val isCurrent = idx == activeIndex
        Text(
          text = step.label,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
          ),
          color = if (idx <= activeIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
