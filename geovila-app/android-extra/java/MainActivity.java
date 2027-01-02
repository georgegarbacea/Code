package ro.geovila.app;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(WidgetBridge.class);
        registerPlugin(LightsPlugin.class);
        registerPlugin(SolarPlugin.class);
        super.onCreate(savedInstanceState);
        // the layout is made for this size; the phone's font setting would break it
        getBridge().getWebView().getSettings().setTextZoom(100);
    }
}
