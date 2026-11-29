package com.futureseed.cleanalert;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import com.google.firebase.storage.UploadTask;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity implements OnMapReadyCallback {
    private static final int LOCATION_PERMISSION_REQUEST = 42;
    private static final int CAMERA_PERMISSION_REQUEST = 43;
    private static final int GALLERY_REQUEST = 700;
    private static final int CAMERA_REQUEST = 701;
    private static final String ADMIN_EMAIL = "admin@mc.com";

    private int currentLayout = R.layout.activity_login;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private String firebaseInitError;
    private Uri selectedPhotoUri;
    private Bitmap capturedPhotoBitmap;
    private boolean waitingForCameraPermission;
    private MapView mapView;
    private GoogleMap googleMap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            FirebaseApp firebaseApp = FirebaseApp.initializeApp(this);
            if (firebaseApp != null || !FirebaseApp.getApps(this).isEmpty()) {
                auth = FirebaseAuth.getInstance();
                db = FirebaseFirestore.getInstance();
            } else {
                firebaseInitError = "Firebase configuration is missing";
            }
        } catch (Exception error) {
            firebaseInitError = "Firebase could not initialize";
        }

        show(R.layout.activity_login);
        if (auth != null && db != null && auth.getCurrentUser() != null) {
            routeUser(auth.getCurrentUser());
        }
    }

    private void show(int layout) {
        currentLayout = layout;
        setContentView(layout);
        wireCurrentScreen();
        if (layout == R.layout.collector_map) setupLiveMap();
        if (layout == R.layout.collector_requests) loadCollectorRequests();
        if (layout == R.layout.admin_submissions) loadAdminSubmissions();
    }

    private void wireCurrentScreen() {
        link(R.id.tvForgotPassword, () -> show(R.layout.activity_forgot_password));
        link(R.id.tvCreateAccount, () -> show(R.layout.activity_register_resident));
        link(R.id.tvLogin, () -> show(R.layout.activity_login));
        link(R.id.tvAlreadyAccount, () -> show(R.layout.activity_login));
        link(R.id.btnSignIn, this::signIn);
        link(R.id.btnCreateAccount, this::createAccount);
        link(R.id.btnSubmitWaste, () -> show(R.layout.resident_submit_waste));
        link(R.id.btnPickPhoto, this::pickPhoto);
        link(R.id.btnTakePhoto, this::takePhoto);
        link(R.id.btnSubmitWasteFinal, this::submitWaste);
        link(R.id.btnHome, () -> show(R.layout.resident_home));
        link(R.id.tvCollector, () -> show(R.layout.activity_register_collector));
        link(R.id.tvResident, () -> show(R.layout.activity_register_resident));
        link(R.id.btnSendResetLink, this::sendPasswordReset);
        link(R.id.btnBackToLogin, () -> show(R.layout.activity_login));
        link(R.id.ivBack, () -> show(R.layout.activity_login));
        link(R.id.btnBack, () -> show(R.layout.activity_login));

        link(R.id.navDashboard, () -> show(R.layout.collector_dashboard));
        link(R.id.navMap, () -> show(R.layout.collector_map));
        link(R.id.navHistory, () -> show(R.layout.collection_history));
        link(R.id.navProfile, () -> show(R.layout.collector_profile));
        link(R.id.btnToggleStatus, () -> { });
        link(R.id.btnStartCollection, () -> show(R.layout.collector_requests));
        link(R.id.btnStartCollectionTwo, () -> show(R.layout.collector_requests));
        link(R.id.btnNavigate, () -> show(R.layout.collector_map));
        link(R.id.btnLogout, this::logout);
        link(R.id.adminLogout, this::logout);
        link(R.id.btnAdminSubmissions, () -> show(R.layout.admin_submissions));
        link(R.id.btnAdminBack, () -> show(R.layout.admin_dashboard));
        link(R.id.btnAdminQueueLogout, this::logout);
        link(R.id.btnCollectorBack, () -> show(R.layout.collector_dashboard));
        link(R.id.btnViewDetails, () -> show(R.layout.collector_profile));

        link(R.id.btnLocality, () -> { });
        link(R.id.btnCity, () -> { });
        link(R.id.tabActive, () -> { });
        link(R.id.tabRedeemed, () -> show(R.layout.resident_redeemed));
        link(R.id.btnViewAll, () -> show(R.layout.resident_my_rewards));
        link(R.id.btnRedeemCafe, () -> show(R.layout.resident_redeemed));
        link(R.id.btnRedeemAmazon, () -> show(R.layout.resident_redeemed));
        link(R.id.btnDone, () -> show(R.layout.resident_my_rewards));
        link(R.id.btnViewMyRewards, () -> show(R.layout.resident_my_rewards));
        link(R.id.btnBackToRewards, () -> show(R.layout.resident_rewards));
        link(R.id.btnRedeem, () -> show(R.layout.resident_redeemed));

        link(R.id.btnZoomIn, () -> { if (googleMap != null) googleMap.animateCamera(CameraUpdateFactory.zoomIn()); });
        link(R.id.btnZoomOut, () -> { if (googleMap != null) googleMap.animateCamera(CameraUpdateFactory.zoomOut()); });
        link(R.id.btnMyLocation, () -> enableMyLocation());
    }

    private void signIn() {
        if (auth == null) {
            toast(firebaseUnavailableMessage());
            return;
        }
        EditText email = findViewById(R.id.etEmail);
        EditText password = findViewById(R.id.etPassword);
        String emailText = email == null ? "" : email.getText().toString().trim();
        String passwordText = password == null ? "" : password.getText().toString();
        if (emailText.isEmpty() || passwordText.isEmpty()) {
            toast("Enter your email and password");
            return;
        }
        auth.signInWithEmailAndPassword(emailText, passwordText)
                .addOnSuccessListener(result -> routeUser(result.getUser()))
                .addOnFailureListener(error -> toast(error.getMessage() == null ? "Sign in failed" : error.getMessage()));
    }

    private void createAccount() {
        if (auth == null || db == null) {
            toast(firebaseUnavailableMessage());
            return;
        }
        EditText email = findViewById(R.id.etEmail);
        EditText password = findViewById(R.id.etPassword);
        EditText confirm = findViewById(R.id.etConfirmPassword);
        String emailText = email == null ? "" : email.getText().toString().trim();
        String passwordText = password == null ? "" : password.getText().toString();
        String confirmText = confirm == null ? passwordText : confirm.getText().toString();
        if (emailText.isEmpty() || passwordText.length() < 6) {
            toast("Use an email and a password with at least 6 characters");
            return;
        }
        if (!passwordText.equals(confirmText)) {
            toast("Passwords do not match");
            return;
        }
        String role = ADMIN_EMAIL.equalsIgnoreCase(emailText)
                ? "admin"
                : (currentLayout == R.layout.activity_register_collector ? "collector" : "resident");
        auth.createUserWithEmailAndPassword(emailText, passwordText)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) return;
                    Map<String, Object> profile = new HashMap<>();
                    profile.put("uid", user.getUid());
                    profile.put("email", emailText);
                    profile.put("role", role);
                    profile.put("createdAt", System.currentTimeMillis());
                    db.collection("users").document(user.getUid()).set(profile)
                            .addOnSuccessListener(done -> routeUser(user))
                            .addOnFailureListener(error -> toast("Account created, but profile setup failed"));
                })
                .addOnFailureListener(error -> toast(error.getMessage() == null ? "Account creation failed" : error.getMessage()));
    }

    private void sendPasswordReset() {
        if (auth == null) {
            toast(firebaseUnavailableMessage());
            return;
        }
        EditText email = findViewById(R.id.etEmail);
        String emailText = email == null ? "" : email.getText().toString().trim();
        if (emailText.isEmpty()) {
            toast("Enter your email address");
            return;
        }
        auth.sendPasswordResetEmail(emailText)
                .addOnSuccessListener(done -> show(R.layout.activity_password_reset))
                .addOnFailureListener(error -> toast(error.getMessage() == null ? "Could not send reset email" : error.getMessage()));
    }

    private void routeUser(FirebaseUser user) {
        if (user == null || db == null) return;
        db.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    String role = snapshot.getString("role");
                    if ("admin".equals(role) || ADMIN_EMAIL.equalsIgnoreCase(user.getEmail())) {
                        show(R.layout.admin_dashboard);
                    } else if ("collector".equals(role)) {
                        show(R.layout.collector_dashboard);
                    } else {
                        show(R.layout.resident_home);
                    }
                })
                .addOnFailureListener(error -> toast("Could not load your profile"));
    }

    private void logout() {
        if (auth != null) auth.signOut();
        show(R.layout.activity_login);
    }

    private void pickPhoto() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(intent, GALLERY_REQUEST);
    }

    private void takePhoto() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            waitingForCameraPermission = true;
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return;
        }
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (intent.resolveActivity(getPackageManager()) == null) {
            toast("No camera app is available on this device.");
            return;
        }
        startActivityForResult(intent, CAMERA_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        View preview = findViewById(R.id.ivWastePhoto);
        if (requestCode == GALLERY_REQUEST && data.getData() != null) {
            selectedPhotoUri = data.getData();
            capturedPhotoBitmap = null;
            if (preview instanceof android.widget.ImageView) {
                ((android.widget.ImageView) preview).setImageURI(selectedPhotoUri);
            }
            toast("Photo selected. Submit it for verification when ready.");
        } else if (requestCode == CAMERA_REQUEST && data.getExtras() != null) {
            Object image = data.getExtras().get("data");
            if (image instanceof Bitmap) {
                capturedPhotoBitmap = (Bitmap) image;
                selectedPhotoUri = null;
                if (preview instanceof android.widget.ImageView) {
                    ((android.widget.ImageView) preview).setImageBitmap(capturedPhotoBitmap);
                }
                toast("Camera photo captured. Submit it for verification when ready.");
            }
        }
    }

    private void submitWaste() {
        if (auth == null || db == null) {
            toast("Firebase is not ready. Sync the project and try again.");
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            toast("Please sign in before submitting waste.");
            return;
        }
        if (selectedPhotoUri == null && capturedPhotoBitmap == null) {
            toast("Choose a photo or take one with the camera first.");
            return;
        }

        String submissionId = db.collection("submissions").document().getId();
        StorageReference photoRef = FirebaseStorage.getInstance().getReference()
                .child("submissions").child(user.getUid()).child(submissionId + ".jpg");
        UploadTask uploadTask;
        if (selectedPhotoUri != null) {
            uploadTask = photoRef.putFile(selectedPhotoUri);
        } else {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            capturedPhotoBitmap.compress(Bitmap.CompressFormat.JPEG, 90, output);
            uploadTask = photoRef.putBytes(output.toByteArray());
        }
        uploadTask.continueWithTask(task -> {
                    if (!task.isSuccessful() && task.getException() != null) {
                        throw task.getException();
                    }
                    return photoRef.getDownloadUrl();
                })
                .addOnSuccessListener(downloadUri -> {
                    Map<String, Object> submission = new HashMap<>();
                    submission.put("submissionId", submissionId);
                    submission.put("residentId", user.getUid());
                    submission.put("photoUrl", downloadUri.toString());
                    submission.put("status", "pending");
                    submission.put("points", 20);
                    submission.put("createdAt", System.currentTimeMillis());
                    db.collection("submissions").document(submissionId).set(submission)
                            .addOnSuccessListener(done -> {
                                selectedPhotoUri = null;
                                capturedPhotoBitmap = null;
                                show(R.layout.resident_submission_success);
                            })
                            .addOnFailureListener(error -> toast("Photo uploaded, but submission record failed"));
                })
                .addOnFailureListener(error -> toast(error.getMessage() == null ? "Photo upload failed" : error.getMessage()));
    }

    private void loadCollectorRequests() {
        LinearLayout list = findViewById(R.id.collectorRequestList);
        TextView status = findViewById(R.id.tvCollectorQueueStatus);
        if (list == null || db == null) return;
        db.collection("submissions").whereEqualTo("status", "pending").limit(20).get()
                .addOnSuccessListener(snapshot -> {
                    list.removeAllViews();
                    if (snapshot.isEmpty()) {
                        status.setText("No pending collection requests right now.");
                        return;
                    }
                    status.setText(snapshot.size() + " pending request(s)");
                    snapshot.getDocuments().forEach(doc -> addSubmissionCard(list, doc.getId(), doc.getString("residentId"), doc.getString("status"), false));
                })
                .addOnFailureListener(error -> status.setText("Could not load requests. Check Firestore rules."));
    }

    private void loadAdminSubmissions() {
        LinearLayout list = findViewById(R.id.adminSubmissionList);
        TextView status = findViewById(R.id.tvAdminQueueStatus);
        if (list == null || db == null) return;
        db.collection("submissions").limit(50).get()
                .addOnSuccessListener(snapshot -> {
                    list.removeAllViews();
                    if (snapshot.isEmpty()) {
                        status.setText("No resident submissions yet.");
                        return;
                    }
                    status.setText(snapshot.size() + " submission(s) found");
                    snapshot.getDocuments().forEach(doc -> addSubmissionCard(list, doc.getId(), doc.getString("residentId"), doc.getString("status"), true));
                })
                .addOnFailureListener(error -> status.setText("Could not load submissions. Check Firestore rules."));
    }

    private void addSubmissionCard(LinearLayout list, String submissionId, String residentId, String state, boolean admin) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(18, 16, 18, 16);
        card.setBackgroundResource(R.drawable.bg_white_card);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.setMargins(0, 0, 0, 14);
        list.addView(card, cardParams);

        TextView title = new TextView(this);
        title.setText("Waste submission");
        title.setTextColor(Color.rgb(17, 24, 39));
        title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(title);

        TextView details = new TextView(this);
        details.setText("Resident: " + (residentId == null ? "Unknown" : residentId) + "\\nStatus: " + (state == null ? "pending" : state));
        details.setTextColor(Color.rgb(107, 114, 128));
        details.setTextSize(12);
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(-1, -2);
        detailsParams.setMargins(0, 8, 0, 12);
        card.addView(details, detailsParams);

        if (admin && "pending".equals(state)) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            TextView approve = queueButton("Approve");
            TextView reject = queueButton("Reject");
            actions.addView(approve, new LinearLayout.LayoutParams(0, 44, 1));
            LinearLayout.LayoutParams rejectParams = new LinearLayout.LayoutParams(0, 44, 1);
            rejectParams.setMargins(10, 0, 0, 0);
            actions.addView(reject, rejectParams);
            card.addView(actions);
            approve.setOnClickListener(v -> updateSubmissionStatus(submissionId, "approved", true));
            reject.setOnClickListener(v -> updateSubmissionStatus(submissionId, "rejected", true));
        } else if (!admin && "pending".equals(state)) {
            TextView accept = queueButton("Accept collection");
            card.addView(accept, new LinearLayout.LayoutParams(-1, 44));
            accept.setOnClickListener(v -> updateSubmissionStatus(submissionId, "assigned", false));
        }
    }

    private TextView queueButton(String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(13);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setBackgroundResource(R.drawable.bg_button_green);
        return button;
    }

    private void updateSubmissionStatus(String submissionId, String status, boolean reviewed) {
        if (db == null) return;
        FirebaseUser user = auth == null ? null : auth.getCurrentUser();
        if (user == null) {
            toast("Please sign in again.");
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", status);
        if (reviewed) {
            updates.put("reviewedBy", user.getUid());
            updates.put("reviewedAt", System.currentTimeMillis());
        } else {
            updates.put("collectorId", user.getUid());
            updates.put("assignedAt", System.currentTimeMillis());
        }
        db.collection("submissions").document(submissionId).update(updates)
                .addOnSuccessListener(done -> {
                    toast("Submission updated: " + status);
                    show(currentLayout);
                })
                .addOnFailureListener(error -> toast("Update failed. Deploy the latest Firestore rules."));
    }

    private void setupLiveMap() {
        if (BuildConfig.MAPS_API_KEY.startsWith("YOUR_")) return;
        FrameLayout container = findViewById(R.id.mapContainer);
        if (container == null) return;
        View designMap = container.getChildAt(0);
        if (mapView == null) {
            if (designMap != null) container.removeView(designMap);
            mapView = new MapView(this);
            container.addView(mapView, 0);
            mapView.onCreate(null);
            mapView.getMapAsync(this);
        }
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        googleMap = map;
        LatLng bengaluru = new LatLng(12.9716, 77.5946);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(bengaluru, 13f));
        map.addMarker(new MarkerOptions().position(bengaluru).title("Current collection area"));
        map.addMarker(new MarkerOptions().position(new LatLng(12.975, 77.601)).title("Pickup request"));
        map.getUiSettings().setZoomControlsEnabled(false);
    }

    private void enableMyLocation() {
        if (googleMap == null) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION_REQUEST);
            return;
        }
        googleMap.setMyLocationEnabled(true);
    }

    private void link(int id, Runnable action) {
        View view = findViewById(id);
        if (view != null) view.setOnClickListener(v -> action.run());
    }

    private String firebaseUnavailableMessage() {
        return firebaseInitError == null
                ? "Firebase is not ready. Check google-services.json and sync Gradle."
                : firebaseInitError + ". Check google-services.json and sync Gradle.";
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override protected void onStart() { super.onStart(); if (mapView != null) mapView.onStart(); }
    @Override protected void onResume() { super.onResume(); if (mapView != null) mapView.onResume(); }
    @Override protected void onPause() { if (mapView != null) mapView.onPause(); super.onPause(); }
    @Override protected void onStop() { if (mapView != null) mapView.onStop(); super.onStop(); }
    @Override protected void onDestroy() { if (mapView != null) mapView.onDestroy(); super.onDestroy(); }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            boolean shouldOpen = waitingForCameraPermission;
            waitingForCameraPermission = false;
            if (granted && shouldOpen) takePhoto();
            else if (!granted) toast("Camera permission is required to take a waste photo.");
        } else if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) enableMyLocation();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    public void onBackPressed() {
        if (currentLayout != R.layout.activity_login) show(R.layout.activity_login);
        else super.onBackPressed();
    }
}
