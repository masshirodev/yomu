package dev.masshiro.yomu

import android.app.Activity
import android.view.View
import android.widget.EditText
import android.widget.TextView
import dev.masshiro.yomu.core.YomuAddress
import dev.masshiro.yomu.core.YomuClient
import dev.masshiro.yomu.core.YomuClient.Status
import kotlin.concurrent.thread

/** The part of the app's screen that connects it to the owner's yomu, and says whether that answers. */
class Connecting(private val screen: Activity, head: View) {
	private val settings = Settings(screen)
	private val says = head.findViewById<TextView>(R.id.yomu_says)
	private val form = head.findViewById<View>(R.id.yomu_form)
	private val change = head.findViewById<View>(R.id.yomu_change)
	private val address = head.findViewById<EditText>(R.id.yomu_address)
	private val token = head.findViewById<EditText>(R.id.yomu_token)

	init {
		head.findViewById<View>(R.id.yomu_connect).setOnClickListener { connect() }
		change.setOnClickListener { edit(true) }
		address.setText(settings.address)
		val known = settings.address
		if (known != null) {
			edit(false)
			ask(known) { settings.yomu() }
		}
	}

	private fun edit(on: Boolean) {
		form.visibility = if (on) View.VISIBLE else View.GONE
		change.visibility = if (on) View.GONE else View.VISIBLE
	}

	private fun connect() {
		val at = when (val parsed = YomuAddress.parse(address.text.toString())) {
			YomuAddress.Parsed.NotAnAddress -> return says.setText(R.string.yomu_no_address)
			YomuAddress.Parsed.NeedsHttps -> return says.setText(R.string.yomu_needs_https)
			is YomuAddress.Parsed.Ok -> parsed.address
		}
		val given = token.text.toString().trim()
		if (given.isEmpty()) return says.setText(R.string.yomu_no_token)
		ask("$at", then = { status ->
			// A yomu that is only out of reach now is kept; one that says no is not.
			if (status == Status.HERE || status == Status.UNREACHABLE) {
				settings.address = "$at"
				settings.token = given
			}
			// It is drawn as dots, so a wrong one can't be corrected, only given again.
			if (status == Status.HERE || status == Status.WRONG_TOKEN) token.text.clear()
			if (status == Status.HERE) {
				edit(false)
				Outbox.of(screen).send(now = true)
			}
		}) { YomuClient(at, given) }
	}

	private fun ask(name: String, then: (Status) -> Unit = {}, client: () -> YomuClient?) {
		says.text = screen.getString(R.string.yomu_asking, name)
		thread {
			val status = client()?.status() ?: Status.WRONG_TOKEN
			screen.runOnUiThread {
				says.text = screen.getString(
					when (status) {
						Status.HERE -> R.string.yomu_here
						Status.WRONG_TOKEN -> R.string.yomu_wrong_token
						Status.PHONE_NOT_SET_UP -> R.string.yomu_not_set_up
						Status.NOT_YOMU -> R.string.yomu_not_yomu
						Status.UNREACHABLE -> R.string.yomu_unreachable
					},
					name,
				)
				then(status)
			}
		}
	}
}
