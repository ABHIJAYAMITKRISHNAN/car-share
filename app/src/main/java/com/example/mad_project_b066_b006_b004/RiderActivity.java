package com.example.mad_project_b066_b006_b004;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import android.graphics.Color;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Rider view: pickup & drop + find matching hosts + map display */
public class RiderActivity extends AppCompatActivity implements OnMapReadyCallback {

    private EditText etPickup, etDrop;
    private Button btnSaveRequest, btnFindHosts, btnLogout;
    private LinearLayout hostsContainer;
    private TextView tvRole;
    private GoogleMap map;
    private FusedLocationProviderClient fusedLocation;
    private FirebaseFirestore db;
    private SharedPreferences prefs;
    private Geocoder geocoder;

    private LatLng riderPickup, riderDrop;

    private static final double INR_PER_KM = 40.0;
    private static final double PATH_THRESHOLD_KM = 2.0; // within 2km of host route

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rider);

        prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        fusedLocation = LocationServices.getFusedLocationProviderClient(this);
        db = FirebaseFirestore.getInstance();
        geocoder = new Geocoder(this, Locale.getDefault());

        tvRole = findViewById(R.id.tvRole);
        tvRole.setText("Role: rider");

        etPickup = findViewById(R.id.etPickup);
        etDrop = findViewById(R.id.etDrop);
        btnSaveRequest = findViewById(R.id.btnSaveRequest);
        btnFindHosts = findViewById(R.id.btnFindHosts);
        btnLogout = findViewById(R.id.btnLogout);
        hostsContainer = findViewById(R.id.hostsContainer);

        // 🔹 Handle Logout button click
        btnLogout.setOnClickListener(v -> {
            SharedPreferences.Editor editor = prefs.edit();
            editor.clear();
            editor.apply();

            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);

            Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show();
        });

        // 🔹 Map setup
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapRider);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        // 🔹 Buttons
        btnSaveRequest.setOnClickListener(v -> saveRiderRequest());
        btnFindHosts.setOnClickListener(v -> findMatchingHosts());
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 2);
            return;
        }
        map.setMyLocationEnabled(true);

        fusedLocation.getLastLocation().addOnSuccessListener(loc -> {
            if (loc != null) {
                LatLng me = new LatLng(loc.getLatitude(), loc.getLongitude());
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(me, 13f));
                map.addMarker(new MarkerOptions().position(me).title("You"));
            }
        });
    }

    private void saveRiderRequest() {
        String pickup = etPickup.getText().toString().trim();
        String drop = etDrop.getText().toString().trim();
        if (TextUtils.isEmpty(pickup) || TextUtils.isEmpty(drop)) {
            Toast.makeText(this, "Enter pickup and drop", Toast.LENGTH_SHORT).show();
            return;
        }

        riderPickup = geocodeToLatLng(pickup);
        riderDrop = geocodeToLatLng(drop);
        if (riderPickup == null || riderDrop == null) {
            Toast.makeText(this, "Could not find locations (try a more specific address)", Toast.LENGTH_LONG).show();
            return;
        }

        if (map != null) {
            map.clear();

            // Add pickup and drop markers
            map.addMarker(new MarkerOptions().position(riderPickup).title("Pickup"));
            map.addMarker(new MarkerOptions().position(riderDrop).title("Drop"));

            // ✅ Draw a blue line between pickup and drop
            PolylineOptions polylineOptions = new PolylineOptions()
                    .add(riderPickup)
                    .add(riderDrop)
                    .width(10)
                    .color(Color.BLUE)
                    .geodesic(true);
            map.addPolyline(polylineOptions);

            // ✅ Adjust camera to show both points
            LatLngBounds bounds = new LatLngBounds.Builder()
                    .include(riderPickup)
                    .include(riderDrop)
                    .build();
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100)); // 100 = padding
        }

        String phone = prefs.getString("phone", "unknown");
        Map<String, Object> doc = new HashMap<>();
        doc.put("riderPhone", phone);
        doc.put("pickupText", pickup);
        doc.put("dropText", drop);
        doc.put("pickupLat", riderPickup.latitude);
        doc.put("pickupLng", riderPickup.longitude);
        doc.put("dropLat", riderDrop.latitude);
        doc.put("dropLng", riderDrop.longitude);
        doc.put("timestamp", System.currentTimeMillis());

        db.collection("riders").add(doc)
                .addOnSuccessListener(r -> Toast.makeText(this, "Request saved!", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void findMatchingHosts() {
        if (riderPickup == null || riderDrop == null) {
            Toast.makeText(this, "Save your request first", Toast.LENGTH_SHORT).show();
            return;
        }
        hostsContainer.removeAllViews();

        db.collection("hosts").get().addOnSuccessListener(qs -> {
            if (qs.isEmpty()) {
                TextView tv = new TextView(this);
                tv.setText("No hosts yet.");
                hostsContainer.addView(tv);
                return;
            }

            double tripKm = DistanceUtil.haversineKm(riderPickup.latitude, riderPickup.longitude, riderDrop.latitude, riderDrop.longitude);
            double price = tripKm * INR_PER_KM;

            for (DocumentSnapshot d : qs.getDocuments()) {
                Double sLat = d.getDouble("startLat");
                Double sLng = d.getDouble("startLng");
                Double eLat = d.getDouble("endLat");
                Double eLng = d.getDouble("endLng");
                String hostPhone = d.getString("hostPhone");
                String pickupText = d.getString("pickupText");
                String dropText = d.getString("dropText");

                if (sLat == null || sLng == null || eLat == null || eLng == null) continue;

                LatLng start = new LatLng(sLat, sLng);
                LatLng end = new LatLng(eLat, eLng);

                double distToPath = DistanceUtil.distancePointToSegmentKm(riderPickup, start, end);
                if (distToPath <= PATH_THRESHOLD_KM) {
                    TextView item = new TextView(this);
                    item.setText(
                            "Host: " + (hostPhone == null ? "-" : hostPhone) + "\n" +
                                    "Route: " + pickupText + " → " + dropText + "\n" +
                                    String.format("Your trip: %.2f km | Price: ₹%.2f", tripKm, price)
                    );
                    item.setPadding(12, 16, 12, 16);
                    hostsContainer.addView(item);
                }
            }

            if (hostsContainer.getChildCount() == 0) {
                TextView tv = new TextView(this);
                tv.setText("No hosts passing near your pickup.");
                hostsContainer.addView(tv);
            }
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Failed to load hosts: " + e.getMessage(), Toast.LENGTH_LONG).show()
        );
    }

    private LatLng geocodeToLatLng(String address) {
        try {
            List<Address> list = geocoder.getFromLocationName(address, 1);
            if (list != null && !list.isEmpty()) {
                Address a = list.get(0);
                return new LatLng(a.getLatitude(), a.getLongitude());
            }
        } catch (IOException ignored) {}
        return null;
    }
}