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

/** Host view: top = pickup/drop + save + see matching riders; bottom = map */
public class HostActivity extends AppCompatActivity implements OnMapReadyCallback {

    private EditText etPickup, etDrop, etSeats;
    private Button btnSaveHost, btnRefreshMatches, btnLogout;
    private LinearLayout matchesContainer;
    private TextView tvRole;
    private GoogleMap map;
    private FusedLocationProviderClient fusedLocation;
    private FirebaseFirestore db;
    private SharedPreferences prefs;
    private Geocoder geocoder;

    private LatLng hostStart, hostEnd; // path endpoints

    private static final double INR_PER_KM = 40.0;
    private static final double PATH_THRESHOLD_KM = 2.0; // rider pickup must be within 2km of host path

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_host);

        prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        fusedLocation = LocationServices.getFusedLocationProviderClient(this);
        db = FirebaseFirestore.getInstance();
        geocoder = new Geocoder(this, Locale.getDefault());

        tvRole = findViewById(R.id.tvRole);
        tvRole.setText("Role: host");

        etPickup = findViewById(R.id.etPickup);
        etDrop = findViewById(R.id.etDrop);
        etSeats = findViewById(R.id.etSeats);
        btnSaveHost = findViewById(R.id.btnSaveHost);
        btnRefreshMatches = findViewById(R.id.btnRefreshMatches);
        btnLogout = findViewById(R.id.btnLogout);
        matchesContainer = findViewById(R.id.matchesContainer);

        // 🔹 Handle Logout button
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
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapHost);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        btnSaveHost.setOnClickListener(v -> saveHostRoute());
        btnRefreshMatches.setOnClickListener(v -> loadMatchingRiders());
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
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

    private void saveHostRoute() {
        String pickup = etPickup.getText().toString().trim();
        String drop = etDrop.getText().toString().trim();
        String seatsStr = etSeats.getText().toString().trim();

        if (TextUtils.isEmpty(pickup) || TextUtils.isEmpty(drop) || TextUtils.isEmpty(seatsStr)) {
            Toast.makeText(this, "Enter pickup, drop and seats", Toast.LENGTH_SHORT).show();
            return;
        }

        int seats = 1;
        try { seats = Integer.parseInt(seatsStr); } catch (Exception ignored) {}

        hostStart = geocodeToLatLng(pickup);
        hostEnd = geocodeToLatLng(drop);

        if (hostStart == null || hostEnd == null) {
            Toast.makeText(this, "Could not find locations (try a more specific address)", Toast.LENGTH_LONG).show();
            return;
        }

        // ✅ Show markers and path on map
        if (map != null) {
            map.clear();
            map.addMarker(new MarkerOptions().position(hostStart).title("Host Pickup"));
            map.addMarker(new MarkerOptions().position(hostEnd).title("Host Drop"));

            // Draw polyline between pickup and drop
            PolylineOptions polylineOptions = new PolylineOptions()
                    .add(hostStart)
                    .add(hostEnd)
                    .width(10)
                    .color(Color.BLUE)
                    .geodesic(true);
            map.addPolyline(polylineOptions);

            // Adjust camera to show both points
            LatLngBounds bounds = new LatLngBounds.Builder()
                    .include(hostStart)
                    .include(hostEnd)
                    .build();
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));
        }

        String phone = prefs.getString("phone", "unknown");

        Map<String, Object> doc = new HashMap<>();
        doc.put("hostPhone", phone);
        doc.put("seats", seats);
        doc.put("pickupText", pickup);
        doc.put("dropText", drop);
        doc.put("startLat", hostStart.latitude);
        doc.put("startLng", hostStart.longitude);
        doc.put("endLat", hostEnd.latitude);
        doc.put("endLng", hostEnd.longitude);
        doc.put("timestamp", System.currentTimeMillis());

        // Save to Firestore: 'hosts' collection
        db.collection("hosts").add(doc)
                .addOnSuccessListener(r -> {
                    Toast.makeText(this, "Host route saved!", Toast.LENGTH_SHORT).show();
                    loadMatchingRiders();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void loadMatchingRiders() {
        if (hostStart == null || hostEnd == null) {
            Toast.makeText(this, "Save your host route first", Toast.LENGTH_SHORT).show();
            return;
        }
        matchesContainer.removeAllViews();

        db.collection("riders").get().addOnSuccessListener(qs -> {
            if (qs.isEmpty()) {
                TextView tv = new TextView(this);
                tv.setText("No riders yet.");
                matchesContainer.addView(tv);
                return;
            }

            for (DocumentSnapshot d : qs.getDocuments()) {
                Double rPickLat = d.getDouble("pickupLat");
                Double rPickLng = d.getDouble("pickupLng");
                Double rDropLat = d.getDouble("dropLat");
                Double rDropLng = d.getDouble("dropLng");
                String riderPhone = d.getString("riderPhone");
                String pickupText = d.getString("pickupText");
                String dropText = d.getString("dropText");

                if (rPickLat == null || rPickLng == null || rDropLat == null || rDropLng == null) continue;

                LatLng riderPickup = new LatLng(rPickLat, rPickLng);
                LatLng riderDrop = new LatLng(rDropLat, rDropLng);

                // check if riderPickup is near the host path
                double distToPath = DistanceUtil.distancePointToSegmentKm(riderPickup, hostStart, hostEnd);
                if (distToPath <= PATH_THRESHOLD_KM) {
                    double riderTripKm = DistanceUtil.haversineKm(riderPickup.latitude, riderPickup.longitude, riderDrop.latitude, riderDrop.longitude);
                    double price = riderTripKm * INR_PER_KM;

                    TextView item = new TextView(this);
                    item.setText(
                            "Rider: " + (riderPhone == null ? "-" : riderPhone) + "\n" +
                                    "Pickup: " + pickupText + "\n" +
                                    "Drop: " + dropText + "\n" +
                                    String.format("Trip: %.2f km | Price: ₹%.2f", riderTripKm, price)
                    );
                    item.setPadding(12, 16, 12, 16);
                    matchesContainer.addView(item);
                }
            }

            if (matchesContainer.getChildCount() == 0) {
                TextView tv = new TextView(this);
                tv.setText("No riders on your path yet.");
                matchesContainer.addView(tv);
            }
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Failed to load riders: " + e.getMessage(), Toast.LENGTH_LONG).show()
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