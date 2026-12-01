package com.dayos.app.ui.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import java.time.LocalDate

@Composable
fun FinanceScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val transactions by vm.transactions.collectAsState()
    val budgets by vm.budgets.collectAsState()

    var showAddTx by remember { mutableStateOf(false) }

    val currentMonthPrefix = remember { LocalDate.now().toString().take(7) } // yyyy-MM
    val monthTxs = remember(transactions) { transactions.filter { it.dateIso.startsWith(currentMonthPrefix) } }
    val monthIncome = monthTxs.filter { it.type == "INCOME" }.sumOf { it.amount }
    val monthExpense = monthTxs.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    val netBalance = monthIncome - monthExpense

    val expenseByCategory = remember(monthTxs) {
        monthTxs.filter { it.type == "EXPENSE" }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    Text("Finance", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                }
            }

            // Monthly Summary
            item {
                DayosSectionHeader(title = "This Month ($currentMonthPrefix)")
                DayosSurfaceContainer(elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("INCOME", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                            Text("₹%.0f".format(monthIncome), style = MaterialTheme.typography.titleMedium, color = c.success)
                        }
                        Column {
                            Text("EXPENSES", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                            Text("₹%.0f".format(monthExpense), style = MaterialTheme.typography.titleMedium, color = c.danger)
                        }
                        Column {
                            Text("NET", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                            Text(
                                "₹%.0f".format(netBalance),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (netBalance >= 0) c.textPrimary else c.danger
                            )
                        }
                    }
                }
            }

            // Category Breakdown
            if (expenseByCategory.isNotEmpty()) {
                item {
                    DayosSectionHeader(title = "Spending Breakdown")
                    DayosSurfaceContainer {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            expenseByCategory.forEach { (cat, total) ->
                                val budget = budgets.firstOrNull { it.category.equals(cat, true) }?.monthlyLimit
                                val ratio = if (budget != null && budget > 0) {
                                    (total / budget).toFloat().coerceIn(0f, 1f)
                                } else {
                                    (total / maxOf(1.0, monthExpense)).toFloat().coerceIn(0f, 1f)
                                }
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cat, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                                        Text(
                                            text = if (budget != null) "₹%.0f / ₹%.0f".format(total, budget) else "₹%.0f".format(total),
                                            style = TabularTimeStyle,
                                            color = if (budget != null && total > budget) c.danger else c.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                        color = if (budget != null && total > budget) c.danger else c.accent,
                                        trackColor = c.surfaceSubtle
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Transaction History
            item {
                DayosSectionHeader(title = "Transactions")
                if (transactions.isEmpty()) {
                    Text(
                        text = "No transactions recorded yet. Tap + for fast manual entry — local only, zero bank permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }

            items(transactions, key = { it.id }) { tx ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tx.category, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                        Text(
                            text = if (tx.note.isNotBlank()) "${tx.dateIso}  ·  ${tx.note}" else tx.dateIso,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textTertiary
                        )
                    }
                    Text(
                        text = (if (tx.type == "INCOME") "+₹%.0f" else "-₹%.0f").format(tx.amount),
                        style = TabularTimeStyle,
                        color = if (tx.type == "INCOME") c.success else c.textPrimary
                    )
                    IconButton(onClick = { vm.deleteTransaction(tx.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = c.textTertiary, modifier = Modifier.size(16.dp))
                    }
                }
                DayosHairline()
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }

        FloatingActionButton(
            onClick = { showAddTx = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add transaction")
        }
    }

    if (showAddTx) {
        AddTransactionDialog(
            onDismiss = { showAddTx = false },
            onAdd = { type, amount, cat, note ->
                vm.addTransaction(type, amount, cat, note)
                showAddTx = false
            }
        )
    }
}

@Composable
private fun AddTransactionDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Double, String, String) -> Unit
) {
    var type by remember { mutableStateOf("EXPENSE") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }
    var note by remember { mutableStateOf("") }

    val categories = if (type == "EXPENSE") {
        listOf("Food", "Hostel", "Transport", "Subscriptions", "Education", "Shopping")
    } else {
        listOf("Allowance", "Stipend", "Freelance", "Other")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Transaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "EXPENSE", onClick = { type = "EXPENSE"; category = "Food" }, label = { Text("Expense") })
                    FilterChip(selected = type == "INCOME", onClick = { type = "INCOME"; category = "Allowance" }, label = { Text("Income") })
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(3).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.drop(3).take(3).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                if (amt > 0.0) onAdd(type, amt, category, note)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
