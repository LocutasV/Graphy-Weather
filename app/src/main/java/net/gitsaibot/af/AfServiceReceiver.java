package net.gitsaibot.af;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import net.gitsaibot.af.AfProvider.AfWidgets;
import net.gitsaibot.af.util.AfWidgetInfo;

public class AfServiceReceiver extends BroadcastReceiver {

	private static final String TAG = "AfServiceReceiver";

	@Override
	public void onReceive(Context context, Intent intent) {
		String action = intent.getAction();

		if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
			AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
			int[] appWidgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, AfWidget.class));
			for (int appWidgetId : appWidgetIds) {
				Intent updateIntent = new Intent(AfWorker.ACTION_UPDATE_WIDGET)
						.setData(ContentUris.withAppendedId(AfWidgets.CONTENT_URI, appWidgetId));
				AfWorkManager.enqueueWork(context, updateIntent);
			}
		} else if (AfWorker.ACTION_SCROLL_BACK.equals(action) || AfWorker.ACTION_SCROLL_FORWARD.equals(action)) {
			// Scrolling only redraws from the stored forecast. It is done here rather than
			// through WorkManager: it is quicker, and it must not replace the scheduled
			// update of the widget (same unique work name).
			final boolean forward = AfWorker.ACTION_SCROLL_FORWARD.equals(action);
			final Uri widgetUri = intent.getData();
			final Context appContext = context.getApplicationContext();
			if (widgetUri == null) return;

			final PendingResult pendingResult = goAsync();
			new Thread(() -> {
				try {
					scroll(appContext, widgetUri, forward);
				} catch (Exception e) {
					Log.d(TAG, "Scroll failed: " + e);
				} finally {
					pendingResult.finish();
				}
			}, "af-scroll").start();
		} else {
			AfWorkManager.enqueueWork(context, intent);
		}
	}

	private static void scroll(Context context, Uri widgetUri, boolean forward) throws Exception {
		int appWidgetId = (int) ContentUris.parseId(widgetUri);

		int current = AfScrollState.getOffsetHours(context, appWidgetId);
		int step = AfScrollState.getStepHours(context, appWidgetId);
		int max = AfScrollState.getMaxOffsetHours(context, appWidgetId);
		AfScrollState.setOffsetHours(context, appWidgetId, AfScrollState.computeNewOffset(current, step, max, forward));

		AfWidgetInfo widgetInfo = AfWidgetInfo.build(context, widgetUri);
		widgetInfo.loadSettings(context);
		AfSettings afSettings = AfSettings.build(context, widgetInfo);
		afSettings.loadSettings();

		if (afSettings.getCalibrationTarget() == appWidgetId) {
			return; // the calibration screen is shown, nothing to scroll
		}

		if (!AfUpdate.build(context, widgetInfo, afSettings).renderOnly()) {
			// No stored forecast (e.g. after a data source change): run a normal update
			AfWorkManager.enqueueWork(context, new Intent(AfWorker.ACTION_UPDATE_WIDGET).setData(widgetUri));
		}
	}
}
