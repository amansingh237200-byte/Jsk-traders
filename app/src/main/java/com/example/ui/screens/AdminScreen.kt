package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.ui.components.OrderStatusBadge
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StockAvailabilityBadge
import com.example.ui.components.formatInr
import com.example.ui.components.formatOrderDate
import com.example.ui.viewmodel.UiState

private enum class AdminSection(val label: String) {
  ORDER_DESK("Order Desk"),
  INVENTORY("Inventory"),
}

@Composable
fun AdminScreen(
  allOrdersState: UiState<List<Order>>,
  productsState: UiState<List<Product>>,
  isSubmitting: Boolean,
  onUpdateOrderStatus: (orderId: String, newStatus: OrderStatus, adminNote: String, restoreStock: Boolean) -> Unit,
  onAdjustStock: (productId: String, newStock: Long) -> Unit,
  onUpsertProduct: (
    existingId: String?,
    sku: String,
    name: String,
    description: String,
    category: ProductCategory,
    unitLabel: String,
    price: Double,
    stockQty: Long,
    lowStockThreshold: Long,
    active: Boolean,
    onDone: () -> Unit,
  ) -> Unit,
  onSeedStarterCatalog: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var activeSection by remember { mutableStateOf(AdminSection.ORDER_DESK) }
  var selectedOrderFilter by remember { mutableStateOf<OrderStatus?>(null) }
  var orderBeingEdited by remember { mutableStateOf<Order?>(null) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var showAddProductSheet by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxSize()) {
    SingleChoiceSegmentedButtonRow(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
      AdminSection.entries.forEachIndexed { idx, section ->
        SegmentedButton(
          selected = activeSection == section,
          onClick = { activeSection = section },
          shape = SegmentedButtonDefaults.itemShape(index = idx, count = AdminSection.entries.size),
          icon = {
            Icon(
              imageVector = if (section == AdminSection.ORDER_DESK) {
                Icons.Filled.LocalShipping
              } else {
                Icons.Filled.Inventory2
              },
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier.testTag("admin_tab_${section.name.lowercase()}"),
        ) {
          Text(section.label)
        }
      }
    }

    when (activeSection) {
      AdminSection.ORDER_DESK -> {
        AdminOrderDeskContent(
          allOrdersState = allOrdersState,
          selectedStatus = selectedOrderFilter,
          onSelectStatus = { selectedOrderFilter = it },
          onOpenStatusEditor = { orderBeingEdited = it },
        )
      }

      AdminSection.INVENTORY -> {
        AdminInventoryContent(
          productsState = productsState,
          onAdjustStock = onAdjustStock,
          onEditProduct = { editingProduct = it },
          onAddProduct = { showAddProductSheet = true },
          onSeedStarterCatalog = onSeedStarterCatalog,
        )
      }
    }
  }

  orderBeingEdited?.let { order ->
    AdminOrderStatusSheet(
      order = order,
      isSubmitting = isSubmitting,
      onDismiss = { orderBeingEdited = null },
      onSave = { newStatus, adminNote, restoreStock ->
        onUpdateOrderStatus(order.id, newStatus, adminNote, restoreStock)
        orderBeingEdited = null
      },
    )
  }

  if (showAddProductSheet || editingProduct != null) {
    AdminProductEditorSheet(
      existingProduct = editingProduct,
      isSubmitting = isSubmitting,
      onDismiss = {
        showAddProductSheet = false
        editingProduct = null
      },
      onSave = { sku, name, desc, cat, unit, price, stock, threshold, active ->
        onUpsertProduct(
          editingProduct?.id,
          sku,
          name,
          desc,
          cat,
          unit,
          price,
          stock,
          threshold,
          active,
        ) {
          showAddProductSheet = false
          editingProduct = null
        }
      },
    )
  }
}

@Composable
private fun AdminOrderDeskContent(
  allOrdersState: UiState<List<Order>>,
  selectedStatus: OrderStatus?,
  onSelectStatus: (OrderStatus?) -> Unit,
  onOpenStatusEditor: (Order) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    when (allOrdersState) {
      UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }

      is UiState.Error -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(allOrdersState.message, color = MaterialTheme.colorScheme.error)
        }
      }

      is UiState.Success -> {
        val orders = allOrdersState.data
        val pendingCount = orders.count { it.parsedStatus == OrderStatus.PENDING }
        val activeCount = orders.count {
          it.parsedStatus in listOf(OrderStatus.CONFIRMED, OrderStatus.PACKED, OrderStatus.SHIPPED)
        }
        val deliveredRevenue = orders
          .filter { it.parsedStatus == OrderStatus.DELIVERED }
          .sumOf { it.totalAmount }

        val filtered = remember(orders, selectedStatus) {
          if (selectedStatus == null) orders else orders.filter { it.parsedStatus == selectedStatus }
        }

        LazyColumn(
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AdminKpiCard(
                label = "Pending",
                value = pendingCount.toString(),
                modifier = Modifier.weight(1f),
              )
              AdminKpiCard(
                label = "In Fulfillment",
                value = activeCount.toString(),
                modifier = Modifier.weight(1f),
              )
              AdminKpiCard(
                label = "Delivered",
                value = formatInr(deliveredRevenue),
                modifier = Modifier.weight(1.3f),
              )
            }
          }

          item {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = selectedStatus == null,
                onClick = { onSelectStatus(null) },
                label = { Text("All (${orders.size})") },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
              )
              OrderStatus.entries.forEach { status ->
                val count = orders.count { it.parsedStatus == status }
                FilterChip(
                  selected = selectedStatus == status,
                  onClick = { onSelectStatus(if (selectedStatus == status) null else status) },
                  label = { Text("${status.label} ($count)") },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                )
              }
            }
          }

          if (filtered.isEmpty()) {
            item {
              Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "No customer orders in this status queue yet.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(20.dp),
                )
              }
            }
          } else {
            items(filtered, key = { it.id }) { order ->
              AdminOrderCard(
                order = order,
                onUpdateStatusClick = { onOpenStatusEditor(order) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminKpiCard(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun AdminOrderCard(
  order: Order,
  onUpdateStatusClick: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_order_card_${order.id}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "${order.orderNumber} · ${order.customerName}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "${formatOrderDate(order.createdAt)} · ${order.customerPhone}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OrderStatusBadge(status = order.parsedStatus)
      }

      Text(
        text = "Address: ${order.deliveryAddress}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      order.items.take(4).forEach { item ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${item.quantity}× ${item.name}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = formatInr(item.lineTotal),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }
      if (order.items.size > 4) {
        Text(
          text = "+${order.items.size - 4} more line items",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      if (!order.adminNote.isNullOrBlank()) {
        Text(
          text = "Dispatch Note: ${order.adminNote}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = formatInr(order.totalAmount),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${order.itemCount} units · ${order.parsedPaymentMethod.label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Button(
          onClick = onUpdateStatusClick,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.testTag("update_status_button_${order.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Update Status")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminOrderStatusSheet(
  order: Order,
  isSubmitting: Boolean,
  onDismiss: () -> Unit,
  onSave: (newStatus: OrderStatus, adminNote: String, restoreStock: Boolean) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedStatus by remember(order) { mutableStateOf(order.parsedStatus) }
  var adminNote by remember(order) { mutableStateOf(order.adminNote.orEmpty()) }
  var restoreStockOnCancel by remember { mutableStateOf(true) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Update ${order.orderNumber}",
        style = MaterialTheme.typography.headlineSmall,
      )
      Text(
        text = "Customer: ${order.customerName} · ${formatInr(order.totalAmount)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Text(
        text = "Select Order Status",
        style = MaterialTheme.typography.titleSmall,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OrderStatus.entries.chunked(3).forEach { rowStatuses ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowStatuses.forEach { status ->
              FilterChip(
                selected = selectedStatus == status,
                onClick = { selectedStatus = status },
                label = { Text(status.label) },
                modifier = Modifier
                  .weight(1f)
                  .testTag("status_option_${status.wireValue.lowercase()}"),
              )
            }
          }
        }
      }

      if (selectedStatus == OrderStatus.CANCELLED && order.parsedStatus != OrderStatus.CANCELLED) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Checkbox(
            checked = restoreStockOnCancel,
            onCheckedChange = { restoreStockOnCancel = it },
          )
          Text(
            text = "Restore ordered units back to warehouse stock",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }

      OutlinedTextField(
        value = adminNote,
        onValueChange = { adminNote = it },
        label = { Text("Dispatch / Status Note (Visible to Customer)") },
        placeholder = { Text("e.g. Dispatched via Tata Ace, LR #9021") },
        maxLines = 3,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_note_input"),
      )

      Button(
        onClick = { onSave(selectedStatus, adminNote, restoreStockOnCancel) },
        enabled = !isSubmitting,
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("save_order_status_button"),
      ) {
        Text(if (isSubmitting) "Saving..." else "Save Status Update")
      }
    }
  }
}

@Composable
private fun AdminInventoryContent(
  productsState: UiState<List<Product>>,
  onAdjustStock: (productId: String, newStock: Long) -> Unit,
  onEditProduct: (Product) -> Unit,
  onAddProduct: () -> Unit,
  onSeedStarterCatalog: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Warehouse SKUs",
        style = MaterialTheme.typography.titleMedium,
      )
      Button(
        onClick = onAddProduct,
        modifier = Modifier.testTag("admin_add_product_button"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Add Product")
      }
    }

    when (productsState) {
      UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }

      is UiState.Error -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(productsState.message, color = MaterialTheme.colorScheme.error)
        }
      }

      is UiState.Success -> {
        val products = productsState.data
        if (products.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text("No products in Firestore yet.")
              Button(onClick = onSeedStarterCatalog) {
                Text("Load Starter Wholesale Catalog")
              }
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            items(products, key = { it.id }) { product ->
              Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  ProductThumbnail(
                    product = product,
                    modifier = Modifier.size(64.dp),
                  )
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "${product.sku} · ${formatInr(product.price)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = product.name,
                      style = MaterialTheme.typography.titleSmall,
                    )
                    StockAvailabilityBadge(product = product)
                  }
                  Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      IconButton(
                        onClick = { onAdjustStock(product.id, (product.stockQty - 1L).coerceAtLeast(0L)) },
                        enabled = product.stockQty > 0L,
                      ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease stock")
                      }
                      OutlinedButton(
                        onClick = { onAdjustStock(product.id, product.stockQty + 10L) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      ) {
                        Text("+10")
                      }
                      IconButton(onClick = { onEditProduct(product) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${product.name}")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminProductEditorSheet(
  existingProduct: Product?,
  isSubmitting: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    sku: String,
    name: String,
    description: String,
    category: ProductCategory,
    unitLabel: String,
    price: Double,
    stockQty: Long,
    lowStockThreshold: Long,
    active: Boolean,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var sku by remember(existingProduct) { mutableStateOf(existingProduct?.sku.orEmpty()) }
  var name by remember(existingProduct) { mutableStateOf(existingProduct?.name.orEmpty()) }
  var description by remember(existingProduct) { mutableStateOf(existingProduct?.description.orEmpty()) }
  var category by remember(existingProduct) {
    mutableStateOf(existingProduct?.parsedCategory ?: ProductCategory.HARDWARE)
  }
  var unitLabel by remember(existingProduct) { mutableStateOf(existingProduct?.unitLabel.orEmpty()) }
  var priceText by remember(existingProduct) {
    mutableStateOf(existingProduct?.price?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
  }
  var stockText by remember(existingProduct) {
    mutableStateOf(existingProduct?.stockQty?.toString() ?: "25")
  }
  var thresholdText by remember(existingProduct) {
    mutableStateOf(existingProduct?.lowStockThreshold?.toString() ?: "10")
  }
  var active by remember(existingProduct) { mutableStateOf(existingProduct?.active ?: true) }
  var errorText by remember { mutableStateOf<String?>(null) }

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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (existingProduct == null) "Add Wholesale Product" else "Edit ${existingProduct.sku}",
        style = MaterialTheme.typography.headlineSmall,
      )

      OutlinedTextField(
        value = sku,
        onValueChange = { sku = it; errorText = null },
        label = { Text("SKU Code") },
        placeholder = { Text("JSK-HW-120") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = name,
        onValueChange = { name = it; errorText = null },
        label = { Text("Product Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("Description & Specs") },
        minLines = 2,
        maxLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )

      Text("Category", style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ProductCategory.entries.forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = { category = cat },
            label = { Text(cat.label) },
          )
        }
      }

      OutlinedTextField(
        value = unitLabel,
        onValueChange = { unitLabel = it; errorText = null },
        label = { Text("Selling Unit (e.g. Box of 50)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = priceText,
          onValueChange = { priceText = it; errorText = null },
          label = { Text("Price (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = stockText,
          onValueChange = { stockText = it; errorText = null },
          label = { Text("Stock Qty") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = thresholdText,
          onValueChange = { thresholdText = it },
          label = { Text("Low Stock Alert At") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Active", style = MaterialTheme.typography.bodyMedium)
          Spacer(Modifier.width(8.dp))
          Switch(checked = active, onCheckedChange = { active = it })
        }
      }

      if (errorText != null) {
        Text(
          text = errorText!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Button(
        onClick = {
          val parsedPrice = priceText.toDoubleOrNull()
          val parsedStock = stockText.toLongOrNull()
          val parsedThreshold = thresholdText.toLongOrNull() ?: 10L
          when {
            sku.trim().length < 2 -> errorText = "SKU must be at least 2 characters."
            name.trim().length < 2 -> errorText = "Product name must be at least 2 characters."
            unitLabel.trim().isEmpty() -> errorText = "Unit label is required."
            parsedPrice == null || parsedPrice <= 0.0 -> errorText = "Enter a valid positive price."
            parsedStock == null || parsedStock < 0L -> errorText = "Enter a valid stock count."
            else -> onSave(
              sku,
              name,
              description,
              category,
              unitLabel,
              parsedPrice,
              parsedStock,
              parsedThreshold.coerceIn(0L, 10000L),
              active,
            )
          }
        },
        enabled = !isSubmitting,
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp),
      ) {
        Text(if (isSubmitting) "Saving..." else "Save Product")
      }
    }
  }
}
