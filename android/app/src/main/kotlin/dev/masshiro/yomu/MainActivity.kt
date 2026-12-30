package dev.masshiro.yomu

import android.app.Activity
import android.os.Bundle

/** The app's own screen. Reading happens over the game, not here. */
class MainActivity : Activity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.main)
	}
}
