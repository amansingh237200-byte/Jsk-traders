package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.StockStatus
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StockAvailabilityBadge
import com.example.ui.components.formatInr
import com.example.ui.viewmodel.StockFilter
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
  productsState: UiState<List<Product>>,
  filteredProducts: List<Product>,
  searchQuery: String,
  selectedCategory: ProductCategory?,
  stockFilter: StockFilter,
  cartItems: List<CartItem>,
  isAdmin: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onCategorySelected: (ProductCategory?) -> Unit,
  onStockFilterSelected: (StockFilter) -> Unit,
  onSetCartQuantity: (Product, Int) -> Unit,
  onOpenCheckout: () -> Unit,
  onSeedStarterCatalog: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var detailProduct by remember { mutableStateOf<Product?>(null) }
  val cartById = remember(cartItems) { cartItems.associateBy { it.product.id } }
  val totalCartUnits = remember(cartItems) { cartItems.sumOf { it.quantity } }
  val totalCartPrice = remember(cartItems) { cartItems.sumOf { it.lineTotal } }

  Box(modifier = modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val columnCount = if (maxWidth >= 620.dp) 2 else 1
      val allProducts = (productsState as? UiState.Success)?.data.orEmpty()
      val inStockCount = allProducts.count { it.active && it.stockStatus == StockStatus.IN_STOCK }
      val lowStockCount = allProducts.count { it.active && it.stockStatus == StockStatus.LOW_STOCK }

      LazyVerticalGrid(
        columns = GridCells.Fixed(columnCount),
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 12.dp,
          bottom = if (cartItems.isNotEmpty()) 96.dp else 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        // Hero Banner
        item(span = { GridItemSpan(columnCount) }) {
          CatalogHeroBanner(
            totalSkus = allProducts.count { it.active },
            inStockCount = inStockCount,
            lowStockCount = lowStockCount,
          )
        }

        // Search Field
        item(span = { GridItemSpan(columnCount) }) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.search_products_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search catalog",
              )
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchQueryChange("") }) {
                  Icon(
                    imageVector = Icons.Filled.Clear,
                    contentDescription = "Clear search",
                  )
                }
              }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("catalog_search_input"),
          )
        }

        // Category & Stock Filter Chips
        item(span = { GridItemSpan(columnCount) }) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategorySelected(null) },
                label = { Text(stringResource(R.string.all_categories)) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.testTag("filter_cat_all"),
              )
              ProductCategory.entries.forEach { category ->
                FilterChip(
                  selected = selectedCategory == category,
                  onClick = {
                    onCategorySelected(if (selectedCategory == category) null else category)
                  },
                  label = { Text(category.label) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                  modifier = Modifier.testTag("filter_cat_${category.wireValue.lowercase()}"),
                )
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              StockFilter.entries.forEach { filter ->
                FilterChip(
                  selected = stockFilter == filter,
                  onClick = { onStockFilterSelected(filter) },
                  label = { Text(filter.label) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                  ),
                  modifier = Modifier.testTag("filter_stock_${filter.name.lowercase()}"),
                )
              }
            }
          }
        }

        // Content States
        when (productsState) {
          UiState.Loading -> {
            item(span = { GridItemSpan(columnCount) }) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator()
              }
            }
          }

          is UiState.Error -> {
            item(span = { GridItemSpan(columnCount) }) {
              CatalogMessageCard(
                title = "Unable to load catalog",
                subtitle = productsState.message,
              )
            }
          }

          is UiState.Success -> {
            if (allProducts.isEmpty()) {
              item(span = { GridItemSpan(columnCount) }) {
                EmptyCatalogCard(
                  isAdmin = isAdmin,
                  onSeedStarterCatalog = onSeedStarterCatalog,
                )
              }
            } else if (filteredProducts.isEmpty()) {
              item(span = { GridItemSpan(columnCount) }) {
                CatalogMessageCard(
                  title = "No matching products",
                  subtitle = "Try clearing your search query or switching category/stock filters.",
                )
              }
            } else {
              items(filteredProducts, key = { it.id }) { product ->
                val qtyInCart = cartById[product.id]?.quantity ?: 0
                ProductCatalogCard(
                  product = product,
                  qtyInCart = qtyInCart,
                  onOpenDetail = { detailProduct = product },
                  onSetQuantity = { newQty -> onSetCartQuantity(product, newQty) },
                )
              }
            }
          }
        }
      }
    }

    // Sticky Checkout Cart Bar
    AnimatedVisibility(
      visible = cartItems.isNotEmpty(),
      enter = slideInVertically { it } + fadeIn(),
      exit = slideOutVertically { it } + fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.ShoppingCart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
            Column {
              Text(
                text = "$totalCartUnits unit${if (totalCartUnits == 1) "" else "s"} in cart",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
              Text(
                text = formatInr(totalCartPrice),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }

          Button(
            onClick = onOpenCheckout,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.testTag("open_checkout_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.ShoppingCartCheckout,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.review_order))
          }
        }
      }
    }
  }

  detailProduct?.let { product ->
    val liveProduct = (productsState as? UiState.Success)?.data
      ?.firstOrNull { it.id == product.id } ?: product
    val qtyInCart = cartById[liveProduct.id]?.quantity ?: 0
    ProductDetailSheet(
      product = liveProduct,
      qtyInCart = qtyInCart,
      onDismiss = { detailProduct = null },
      onSetQuantity = { newQty -> onSetCartQuantity(liveProduct, newQty) },
    )
  }
}

@Composable
private fun CatalogHeroBanner(
  totalSkus: Int,
  inStockCount: Int,
  lowStockCount: Int,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(142.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_hero_warehouse_1797262554611),
        contentDescription = "JSK Traders wholesale warehouse",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              colors = listOf(
                Color(0xFF0A2E38).copy(alpha = 0.92f),
                Color(0xFF0F4C5C).copy(alpha = 0.72f),
              )
            )
          )
      )
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "JSK TRADERS · WHOLESALE",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFCD34D),
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = "Live Supply Catalog",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          BannerStatChip(label = "$totalSkus Active SKUs")
          BannerStatChip(label = "$inStockCount Ready")
          if (lowStockCount > 0) {
            BannerStatChip(label = "$lowStockCount Low Stock")
          }
        }
      }
    }
  }
}

@Composable
private fun BannerStatChip(label: String) {
  Surface(
    color = Color.White.copy(alpha = 0.16f),
    shape = MaterialTheme.shapes.small,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = Color.White,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun ProductCatalogCard(
  product: Product,
  qtyInCart: Int,
  onOpenDetail: () -> Unit,
  onSetQuantity: (Int) -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpenDetail)
      .testTag("product_card_${product.id}"),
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
        modifier = Modifier.size(104.dp),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${product.category.uppercase()} · ${product.sku}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }

        Text(
          text = product.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        StockAvailabilityBadge(product = product)

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = formatInr(product.price),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "per ${product.unitLabel}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (product.stockQty <= 0L) {
            OutlinedButton(
              onClick = {},
              enabled = false,
              shape = MaterialTheme.shapes.small,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text("Unavailable", style = MaterialTheme.typography.labelMedium)
            }
          } else if (qtyInCart == 0) {
            Button(
              onClick = { onSetQuantity(1) },
              shape = MaterialTheme.shapes.small,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("add_to_cart_${product.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text("Add")
            }
          } else {
            QuantityStepper(
              quantity = qtyInCart,
              maxQuantity = product.stockQty.toInt(),
              onDecrement = { onSetQuantity(qtyInCart - 1) },
              onIncrement = { onSetQuantity(qtyInCart + 1) },
            )
          }
        }
      }
    }
  }
}

@Composable
fun QuantityStepper(
  quantity: Int,
  maxQuantity: Int,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.primaryContainer,
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      IconButton(
        onClick = onDecrement,
        modifier = Modifier.size(40.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Remove,
          contentDescription = "Decrease quantity",
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = quantity.toString(),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
      IconButton(
        onClick = onIncrement,
        enabled = quantity < maxQuantity,
        modifier = Modifier.size(40.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = "Increase quantity",
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductDetailSheet(
  product: Product,
  qtyInCart: Int,
  onDismiss: () -> Unit,
  onSetQuantity: (Int) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
      ProductThumbnail(
        product = product,
        modifier = Modifier
          .fillMaxWidth()
          .height(200.dp),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${product.category.uppercase()} · SKU ${product.sku}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        StockAvailabilityBadge(product = product)
      }

      Text(
        text = product.name,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Text(
        text = product.description.ifBlank { "Wholesale trade specification supplied by JSK Traders." },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = formatInr(product.price),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Unit: ${product.unitLabel} · ${product.stockQty} available",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (product.stockQty <= 0L) {
            OutlinedButton(onClick = {}, enabled = false) {
              Text(stringResource(R.string.out_of_stock))
            }
          } else if (qtyInCart == 0) {
            Button(onClick = { onSetQuantity(1) }) {
              Text("Add to Cart")
            }
          } else {
            QuantityStepper(
              quantity = qtyInCart,
              maxQuantity = product.stockQty.toInt(),
              onDecrement = { onSetQuantity(qtyInCart - 1) },
              onIncrement = { onSetQuantity(qtyInCart + 1) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyCatalogCard(
  isAdmin: Boolean,
  onSeedStarterCatalog: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Inventory,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = "Catalog is Ready to Populate",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = if (isAdmin) {
          "Load the starter wholesale inventory or add custom JSK Traders products in the Admin tab."
        } else {
          "JSK Traders is updating live stock items. Check back shortly."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (isAdmin) {
        Button(onClick = onSeedStarterCatalog) {
          Text("Load Starter Wholesale Catalog")
        }
      }
    }
  }
}

@Composable
private fun CatalogMessageCard(
  title: String,
  subtitle: String,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
