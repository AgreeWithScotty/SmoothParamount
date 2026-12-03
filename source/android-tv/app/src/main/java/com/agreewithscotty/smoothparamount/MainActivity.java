package com.agreewithscotty.smoothparamount;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView message = new TextView(this);
        message.setText(R.string.placeholder_message);
        message.setTextSize(24);
        message.setGravity(Gravity.CENTER);
        message.setTextColor(0xFFFFFFFF);
        int padding = (int) (32 * getResources().getDisplayMetrics().density);
        message.setPadding(padding, padding, padding, padding);
        setContentView(message);
    }
}
