package dev.masshiro.yomu;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;

/**
 * A drawn "game" for the tests, in an app of its own. Java, because an app under
 * test keeps Kotlin's library to itself and this one runs without it.
 *
 * <p>Extras: rows (split by /), small (furigana over the second row), bright,
 * flat (one colour and no text), secure (refuses pictures), band and side (this
 * many pixels under and right of the game are left black), top (where the text starts).
 */
public class SceneActivity extends Activity {
	static final int LEFT = 300, TOP = 900, SIZE = 56, STEP = 130;

	private Intent scene;

	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		show(getIntent());
		setContentView(new View(this) {
			@Override
			protected void onDraw(Canvas canvas) {
				paintScene(canvas);
			}

			@Override
			public boolean onTouchEvent(MotionEvent event) {
				if (event.getActionMasked() == MotionEvent.ACTION_DOWN) Log.i("yomu-scene", "touch");
				return true;
			}
		});
		getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
			OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> Log.i("yomu-scene", "back"));
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		show(intent);
		((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0).invalidate();
	}

	private void show(Intent intent) {
		scene = intent;
		getWindow().getAttributes().layoutInDisplayCutoutMode =
			WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
		if (intent.getBooleanExtra("secure", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
		else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
	}

	private void paintScene(Canvas canvas) {
		canvas.drawColor(Color.BLACK);
		if (scene.getBooleanExtra("flat", false)) return;
		boolean bright = scene.getBooleanExtra("bright", false);
		Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		paint.setShader(new LinearGradient(0, 0, canvas.getWidth(), canvas.getHeight(),
			bright ? 0xFFFFE9C9 : 0xFF14213D, bright ? 0xFFBFE3F2 : 0xFF40304A, Shader.TileMode.CLAMP));
		canvas.drawPaint(paint);
		paint.setShader(null);
		paint.setColor(Color.BLACK);
		canvas.drawRect(0, canvas.getHeight() - scene.getIntExtra("band", 0), canvas.getWidth(), canvas.getHeight(), paint);
		canvas.drawRect(canvas.getWidth() - scene.getIntExtra("side", 0), 0, canvas.getWidth(), canvas.getHeight(), paint);
		paint.setColor(bright ? 0xFF202020 : Color.WHITE);
		// The text is placed on the screen, not in the window, so a test knows where it stands.
		int[] at = new int[2];
		getWindow().getDecorView().getLocationOnScreen(at);
		canvas.translate(-at[0], -at[1]);
		String rows = scene.getStringExtra("rows");
		int y = scene.getIntExtra("top", TOP) + SIZE;
		if (rows != null) for (String row : rows.split("/")) {
			paint.setTextSize(SIZE);
			canvas.drawText(row, LEFT, y, paint);
			y += STEP;
		}
		String small = scene.getStringExtra("small");
		if (small != null) {
			paint.setTextSize(SIZE / 2f);
			canvas.drawText(small, LEFT, TOP + STEP - 4, paint);
		}
	}
}
