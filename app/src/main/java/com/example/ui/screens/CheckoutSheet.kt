package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CartItem
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.UserProfile
import com.example.ui.components.formatInr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutSheet(
  cartItems: List<CartItem>,
  profile: UserProfile?,
  defaultName: String,
  isSubmitting: Boolean,
  onSetQuantity: (Product, Int) -> Unit,
  onPlaceOrder: (
    customerName: String,
    customerPhone: String,
    deliveryAddress: String,
    paymentMethod: PaymentMethod,
    notes: String,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var customerName by remember(profile, defaultName) {
    mutableStateOf(profile?.displayName?.ifBlank { defaultName } ?: defaultName)
  }
  var customerPhone by remember(profile) { mutableStateOf(profile?.phone.orEmpty()) }
  var deliveryAddress by remember(profile) { mutableStateOf(profile?.deliveryAddress.orEmpty()) }
  var notes by remember { mutableStateOf("") }
  var paymentMethod by remember { mutableStateOf(PaymentMethod.COD) }
  var validationError by remember { mutableStateOf<String?>(null) }

  val subtotal = remember(cartItems) { cartItems.sumOf { it.lineTotal } }
  val totalUnits = remember(cartItems) { cartItems.sumOf { it.quantity } }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Review & Place Order",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      // Cart Line Items
      Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          cartItems.forEachIndexed { idx, item ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.product.name,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${formatInr(item.product.price)} × ${item.quantity} (${item.product.unitLabel})",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                QuantityStepper(
                  quantity = item.quantity,
                  maxQuantity = item.product.stockQty.toInt(),
                  onDecrement = { onSetQuantity(item.product, item.quantity - 1) },
                  onIncrement = { onSetQuantity(item.product, item.quantity + 1) },
                )
                IconButton(onClick = { onSetQuantity(item.product, 0) }) {
                  Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Remove ${item.product.name}",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
            if (idx < cartItems.lastIndex) {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
          }
        }
      }

      // Delivery & Contact Form
      Text(
        text = "Delivery Details",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      OutlinedTextField(
        value = customerName,
        onValueChange = { customerName = it; validationError = null },
        label = { Text("Recipient / Shop Name") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("checkout_name_input"),
      )

      OutlinedTextField(
        value = customerPhone,
        onValueChange = { customerPhone = it; validationError = null },
        label = { Text("Contact Phone Number") },
        placeholder = { Text("+91 98765 43210") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("checkout_phone_input"),
      )

      OutlinedTextField(
        value = deliveryAddress,
        onValueChange = { deliveryAddress = it; validationError = null },
        label = { Text("Delivery Address") },
        placeholder = { Text("Shop no., street, industrial area, city & PIN") },
        minLines = 2,
        maxLines = 3,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("checkout_address_input"),
      )

      Text(
        text = "Payment Preference",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PaymentMethod.entries.forEach { method ->
          FilterChip(
            selected = paymentMethod == method,
            onClick = { paymentMethod = method },
            label = {
              Text(
                text = when (method) {
                  PaymentMethod.COD -> "COD"
                  PaymentMethod.UPI -> "UPI / Bank"
                  PaymentMethod.CREDIT_KHATA -> "Khata"
                }
              )
            },
            modifier = Modifier.weight(1f),
          )
        }
      }

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text("Order Notes (Optional)") },
        placeholder = { Text("Preferred transport, unloading timing, GST billing info...") },
        maxLines = 2,
        modifier = Modifier.fillMaxWidth(),
      )

      if (validationError != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      // Totals Summary
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "Total ($totalUnits units)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = formatInr(subtotal),
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }

          Button(
            onClick = {
              val cleanName = customerName.trim()
              val cleanPhone = customerPhone.trim()
              val cleanAddr = deliveryAddress.trim()
              when {
                cleanName.isEmpty() -> validationError = "Please enter recipient name."
                cleanPhone.length < 5 -> validationError = "Enter a valid phone number (at least 5 characters)."
                cleanAddr.length < 5 -> validationError = "Enter a complete delivery address (at least 5 characters)."
                else -> onPlaceOrder(cleanName, cleanPhone, cleanAddr, paymentMethod, notes)
              }
            },
            enabled = !isSubmitting && cartItems.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            modifier = Modifier
              .height(48.dp)
              .testTag("place_order_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onSecondary,
                strokeWidth = 2.dp,
              )
              Spacer(Modifier.width(8.dp))
              Text("Placing...")
            } else {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.place_order))
            }
          }
        }
      }
    }
  }
}
