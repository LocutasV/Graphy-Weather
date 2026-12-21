package net.gitsaibot.af;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateUtils;

/**
 * Scroll position of the graph of each widget (Graphy Weather).
 *
 * Kept in its own preferences file, so that it is not part of the settings
 * that are saved per widget, copied as defaults or written to backups.
 */
public final class AfScrollState {

	private static final String PREFS = "af_scroll_state";

	/** After this time without scrolling, the next automatic update shows the current hour again. */
	public static final long RESET_AFTER_MS = 10 * DateUtils.MINUTE_IN_MILLIS;

	private AfScrollState() { }

	private static SharedPreferences prefs(Context context) {
		return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
	}

	public static int getOffsetHours(Context context, int appWidgetId) {
		return prefs(context).getInt("offset_" + appWidgetId, 0);
	}

	public static long getLastScrollTime(Context context, int appWidgetId) {
		return prefs(context).getLong("time_" + appWidgetId, 0L);
	}

	public static int getStepHours(Context context, int appWidgetId) {
		return prefs(context).getInt("step_" + appWidgetId, 6);
	}

	public static int getMaxOffsetHours(Context context, int appWidgetId) {
		return prefs(context).getInt("max_" + appWidgetId, 0);
	}

	/** Called when the user taps a scroll zone. */
	public static void setOffsetHours(Context context, int appWidgetId, int offsetHours) {
		prefs(context).edit()
				.putInt("offset_" + appWidgetId, Math.max(0, offsetHours))
				.putLong("time_" + appWidgetId, System.currentTimeMillis())
				.apply();
	}

	/** Called after a render, with the values the renderer actually used. */
	public static void saveRenderResult(Context context, int appWidgetId, int offsetHours, int stepHours, int maxOffsetHours) {
		prefs(context).edit()
				.putInt("offset_" + appWidgetId, Math.max(0, offsetHours))
				.putInt("step_" + appWidgetId, Math.max(1, stepHours))
				.putInt("max_" + appWidgetId, Math.max(0, maxOffsetHours))
				.apply();
	}

	/** Back to the current hour. */
	public static void reset(Context context, int appWidgetId) {
		prefs(context).edit()
				.putInt("offset_" + appWidgetId, 0)
				.remove("time_" + appWidgetId)
				.apply();
	}

	public static void remove(Context context, int appWidgetId) {
		prefs(context).edit()
				.remove("offset_" + appWidgetId)
				.remove("time_" + appWidgetId)
				.remove("step_" + appWidgetId)
				.remove("max_" + appWidgetId)
				.apply();
	}

	/** New offset for a tap on the back (forward = false) or forward zone. */
	public static int computeNewOffset(int current, int step, int max, boolean forward) {
		int next = forward ? current + Math.max(1, step) : current - Math.max(1, step);
		return Math.max(0, Math.min(Math.max(0, max), next));
	}
}
