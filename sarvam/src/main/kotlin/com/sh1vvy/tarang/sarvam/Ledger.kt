package com.sh1vvy.tarang.sarvam

/** What Sarvam calls cost, in rupees at the pay-as-you-go prices of 25 Dec 2026 (before GST). */
object Prices {
  const val CHAT_IN = 10.0 / 1_000_000
  const val CHAT_OUT = 25.0 / 1_000_000
  const val STT_SECOND = 0.49 / 60

  /** A preview model with no published price counts as the dearest voice, so the cap errs safe. */
  fun voice(model: String): Double = if (model == "bulbul:v4-flash") 2.0 / 1000 else 3.0 / 1000
}

class BudgetSpent(limit: Double) : java.io.IOException("Today's Sarvam budget (₹%.0f) is used up".format(limit))

/** Counts estimated spend and refuses calls past [limit]. The app decides when a new day starts. */
class Ledger(spent: Double = 0.0, private val limit: Double, private val onChange: (Double) -> Unit = {}) {
  var spent = spent
    private set

  @Synchronized fun check(next: Double = 0.0) {
    if (spent + next > limit) throw BudgetSpent(limit)
  }

  @Synchronized fun add(cost: Double) {
    spent += cost
    onChange(spent)
  }
}
