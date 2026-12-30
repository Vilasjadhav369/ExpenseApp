package com.example.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.AccountTypes
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.MoneyFormatter
import com.example.domain.YearMonthKey
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 3-step calm onboarding flow:
 * 1. Welcome, display name & INR preview
 * 2. First monthly budget & wallet opening balances
 * 3. Optional PIN setup or Load Sample Data (all skippable)
 */
@Composable
fun OnboardingScreen(
    repository: LedgerRepository,
    preferencesRepository: PreferencesRepository,
    onRequestPinSetup: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current

    var step by remember { mutableIntStateOf(0) }
    var nameText by remember { mutableStateOf("") }
    var budgetText by remember { mutableStateOf("") }
    var upiOpeningText by remember { mutableStateOf("") }
    var cashOpeningText by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }

    suspend fun persistOnboardingData(loadSample: Boolean) {
        repository.ensureSeeded()
        val cleanName = nameText.trim()
        if (cleanName.isNotEmpty()) {
            preferencesRepository.setDisplayName(cleanName)
        }
        if (loadSample) {
            repository.loadSampleData()
        } else {
            val budgetPaise = MoneyFormatter.parseRupeeInputToPaise(budgetText) ?: 0L
            if (budgetPaise > 0L) {
                repository.saveBudget(
                    yearMonth = YearMonthKey.now().toStorageString(),
                    categoryId = null,
                    limitPaise = budgetPaise
                )
            }
            val accounts = repository.observeAllAccounts().first()
            val upiOpening = MoneyFormatter.parseRupeeInputToPaise(upiOpeningText) ?: 0L
            val cashOpening = MoneyFormatter.parseRupeeInputToPaise(cashOpeningText) ?: 0L
            if (upiOpening > 0L) {
                accounts.firstOrNull { it.type == AccountTypes.UPI_BANK }?.let { acc ->
                    repository.updateAccount(acc.copy(openingBalancePaise = upiOpening))
                }
            }
            if (cashOpening > 0L) {
                accounts.firstOrNull { it.type == AccountTypes.CASH }?.let { acc ->
                    repository.updateAccount(acc.copy(openingBalancePaise = cashOpening))
                }
            }
        }
        preferencesRepository.setOnboardingCompleted(true)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Step dots
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (idx == step) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            preferencesRepository.setOnboardingCompleted(true)
                            isWorking = false
                            onFinish()
                        }
                    },
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text("Skip")
                }
            }

            Spacer(Modifier.height(20.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                label = "onboarding_step"
            ) { currentStep ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (currentStep) {
                        0 -> {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(84.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.rupeeledger_monogram_fg),
                                    contentDescription = "RupeeLedger logo",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "Calm, offline money tracking",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "100% private on your phone. Zero ads, zero internet permission, exact Indian Rupee (₹) math.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = nameText,
                                onValueChange = { nameText = it },
                                label = { Text("What should we call you? (Optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_name_input")
                            )
                        }

                        1 -> {
                            Text(
                                text = "Set your starting point",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Optional — you can always adjust budgets and wallet balances later.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            OutlinedTextField(
                                value = budgetText,
                                onValueChange = { budgetText = it },
                                label = { Text("Monthly budget (₹)") },
                                placeholder = { Text("e.g. 12000") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_budget_input")
                            )
                            OutlinedTextField(
                                value = upiOpeningText,
                                onValueChange = { upiOpeningText = it },
                                label = { Text("UPI / Bank opening balance (₹)") },
                                placeholder = { Text("e.g. 8500") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = cashOpeningText,
                                onValueChange = { cashOpeningText = it },
                                label = { Text("Cash in hand (₹)") },
                                placeholder = { Text("e.g. 1200") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        else -> {
                            Text(
                                text = "Ready when you are",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Start fresh, preview with sample INR entries, or protect casual access with a PIN lock.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Try with sample data", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Adds realistic INR expenses, a split dinner, ATM transfer, and a savings goal.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                isWorking = true
                                                persistOnboardingData(loadSample = true)
                                                isWorking = false
                                                onFinish()
                                            }
                                        },
                                        enabled = !isWorking,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("onboarding_load_sample_button")
                                    ) {
                                        Text("Load Sample Data")
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isWorking = true
                                        persistOnboardingData(loadSample = false)
                                        isWorking = false
                                        onRequestPinSetup()
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("onboarding_setup_pin_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Set up App PIN Lock")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        if (step < 2) {
                            step++
                        } else {
                            scope.launch {
                                isWorking = true
                                persistOnboardingData(loadSample = false)
                                isWorking = false
                                onFinish()
                            }
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("onboarding_next_button")
                ) {
                    if (step == 2) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Fresh", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Continue", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
