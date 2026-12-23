package io.github.karamegy.omda.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.ui.widget.SignaturePadView;

public class DriverFragment extends Fragment {
    private SwipeRefreshLayout swipe;
    private LinearLayout root;
    private List<Models.Vehicle> myVehicles = new ArrayList<>();
    private List<Models.Order> activeOrders = new ArrayList<>();
    private ActivityResultLauncher<String> permLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        permLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) updateVehicleGps();
            else UiKit.toast(getContext(), "يرجى تفعيل إذن GPS");
        });
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dynamic_scroll, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        swipe = v.findViewById(R.id.swipeRefreshDynamic);
        root = v.findViewById(R.id.dynamicContentRoot);
        swipe.setOnRefreshListener(this::load);
        load();
    }

    private void load() {
        swipe.setRefreshing(true);
        String email = FirebaseRepo.currentEmail();
        FirebaseRepo.fetchDriverVehicles(email, new FirebaseRepo.DataCallback<List<Models.Vehicle>>() {
            @Override public void onSuccess(List<Models.Vehicle> allVeh) {
                myVehicles.clear();
                List<String> myPlates = new ArrayList<>();
                for (Models.Vehicle v : allVeh) {
                    if (FirebaseRepo.isStaff() || email.equalsIgnoreCase(v.driver)) {
                        myVehicles.add(v);
                        myPlates.add(v.plate);
                    }
                }
                FirebaseRepo.fetchDriverOrders(email, new FirebaseRepo.DataCallback<List<Models.Order>>() {
                    @Override public void onSuccess(List<Models.Order> allOrd) {
                        activeOrders.clear();
                        for (Models.Order o : allOrd) {
                            boolean delivered = o.status != null && o.status.contains("تم التسليم");
                            boolean assigned = email.equalsIgnoreCase(o.assignedDriver) || myPlates.contains(o.assignedVehicle)
                                    || (FirebaseRepo.isStaff() && !"غير محدد".equals(o.assignedVehicle));
                            if (!delivered && assigned) activeOrders.add(o);
                        }
                        sortNearestFirst();
                        if (isAdded()) { swipe.setRefreshing(false); render(); }
                    }
                    @Override public void onError(String e) { if (isAdded()) swipe.setRefreshing(false); }
                });
            }
            @Override public void onError(String e) { if (isAdded()) swipe.setRefreshing(false); }
        });
    }

    private void sortNearestFirst() {
        double myLat = LocalCache.getSavedLat(requireContext());
        double myLng = LocalCache.getSavedLng(requireContext());
        Collections.sort(activeOrders, (a, b) -> {
            double da = UiKit.distanceKm(myLat, myLng, a.lat, a.lng);
            double db = UiKit.distanceKm(myLat, myLng, b.lat, b.lng);
            return Double.compare(da, db);
        });
    }

    private void render() {
        root.removeAllViews();
        LinearLayout hero = UiKit.heroCard(requireContext());
        hero.addView(UiKit.heading(requireContext(), "بوابة السائق الميداني وخط السير الذكي"));
        StringBuilder vehTxt = new StringBuilder();
        for (Models.Vehicle v : myVehicles) {
            if (vehTxt.length() > 0) vehTxt.append(" | ");
            vehTxt.append(v.plate).append(" (").append(v.model).append(")");
        }
        hero.addView(UiKit.subtext(requireContext(), "السائق: " + FirebaseRepo.currentEmail()
                + "\nالسيارة المسندة: " + (vehTxt.length() > 0 ? vehTxt.toString() : "لا توجد سيارة مسندة")));

        Button btnGps = UiKit.goldButton(requireContext(), "تحديث موقع السيارة الحي (GPS)");
        Button btnScale = UiKit.emeraldButton(requireContext(), "إصدار تذكرة ميزان بسكول رقمية");
        btnGps.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                updateVehicleGps();
            } else {
                permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
            }
        });
        btnScale.setOnClickListener(v -> openWeighbridgeDialog());
        hero.addView(btnGps);
        hero.addView(btnScale);
        root.addView(hero);

        if (activeOrders.isEmpty()) {
            root.addView(UiKit.subtext(requireContext(), "لا توجد شحنات قيد التوصيل حالياً."));
            return;
        }

        double myLat = LocalCache.getSavedLat(requireContext());
        double myLng = LocalCache.getSavedLng(requireContext());

        for (Models.Order o : activeOrders) {
            LinearLayout card = UiKit.card(requireContext());
            double km = UiKit.distanceKm(myLat, myLng, o.lat, o.lng);
            String sid = o.id.length() > 6 ? o.id.substring(0, 6) : o.id;
            card.addView(UiKit.badge(requireContext(), String.format(Locale.US, "شحنة #%s • تبعد %.1f كم • %s", sid, km, o.assignedVehicle), 0xFF173627, 0xFFD4AF37));
            card.addView(UiKit.label(requireContext(), "العميل: " + o.userEmail + " | هاتف: " + o.phone));
            card.addView(UiKit.subtext(requireContext(), String.format(Locale.US, "الإجمالي: %,.0f ج.م (%s) • %d صنف", o.total, o.paymentType, o.items.size())));

            LinearLayout btns = UiKit.row(requireContext());
            Button bNav = UiKit.coloredButton(requireContext(), "ملاحة GPS", 0xFF0284C7, 0xFFFFFFFF);
            Button bCall = UiKit.coloredButton(requireContext(), "اتصال", 0xFF173627, 0xFFFFFFFF);
            Button bPod = UiKit.coloredButton(requireContext(), "توقيع POD", 0xFFD4AF37, 0xFF000000);
            bNav.setOnClickListener(v -> UiKit.openGoogleMapsNav(requireContext(), o.lat, o.lng));
            bCall.setOnClickListener(v -> UiKit.openDialer(requireContext(), o.phone));
            bPod.setOnClickListener(v -> openPodSignatureDialog(o.id));
            btns.addView(bNav); btns.addView(bCall); btns.addView(bPod);
            card.addView(btns);
            root.addView(card);
        }
    }

    private void updateVehicleGps() {
        if (myVehicles.isEmpty()) { UiKit.toast(getContext(), "لا توجد سيارة مسندة لتحديث موقعها"); return; }
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(requireActivity());
            client.getLastLocation().addOnSuccessListener(loc -> {
                if (loc == null) { UiKit.toast(getContext(), "تأكد من تشغيل GPS"); return; }
                LocalCache.saveLocation(requireContext(), loc.getLatitude(), loc.getLongitude());
                Models.Vehicle target = myVehicles.get(0);
                Map<String, Object> up = new HashMap<>();
                up.put("lat", loc.getLatitude());
                up.put("lng", loc.getLongitude());
                up.put("gpsUpdatedAt", FirebaseRepo.nowIso());
                FirebaseRepo.db().collection("vehicles").document(target.id).update(up)
                        .addOnSuccessListener(x -> {
                            UiKit.toast(getContext(), "تم تحديث موقع السيارة الحي بنجاح!");
                            sortNearestFirst();
                            render();
                        });
            });
        } catch (SecurityException ignored) {}
    }

    private void openPodSignatureDialog(String orderId) {
        ScrollView sv = new ScrollView(requireContext());
        sv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(requireContext(), 16);
        box.setPadding(p, p, p, p);

        box.addView(UiKit.heading(requireContext(), "إثبات التسليم والتوقيع الإلكتروني (POD)"));
        EditText etRec = UiKit.textInput(requireContext(), "اسم المستلم بالمزرعة / المخزن");
        SignaturePadView pad = new SignaturePadView(requireContext());
        pad.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(requireContext(), 190)));
        Button bClear = UiKit.coloredButton(requireContext(), "مسح التوقيع", 0xFFDC2626, 0xFFFFFFFF);
        Button bConfirm = UiKit.goldButton(requireContext(), "اعتماد التوقيع وتأكيد التسليم");
        bClear.setOnClickListener(v -> pad.clear());

        box.addView(etRec);
        box.addView(UiKit.label(requireContext(), "توقيع المستلم بالإصبع:"));
        box.addView(pad);
        box.addView(bClear);
        box.addView(bConfirm);
        sv.addView(box);

        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(sv).create();
        bConfirm.setOnClickListener(v -> {
            String rec = etRec.getText().toString().trim();
            if (rec.isEmpty() || !pad.hasSigned()) {
                UiKit.toast(getContext(), "اكتب اسم المستلم وقم بالتوقيع أولاً");
                return;
            }
            Map<String, Object> up = new HashMap<>();
            up.put("status", "تم التسليم بنجاح");
            up.put("podRecipient", rec);
            up.put("podSignature", pad.toDataUrlPng());
            up.put("podTimestamp", FirebaseRepo.nowIso());
            up.put("deliveredAt", FirebaseRepo.nowIso());
            up.put("deliveredBy", FirebaseRepo.currentEmail());
            FirebaseRepo.db().collection("orders").document(orderId).update(up)
                    .addOnSuccessListener(x -> {
                        dlg.dismiss();
                        UiKit.toast(getContext(), "تم اعتماد التوقيع وإغلاق الشحنة بنجاح!");
                        load();
                    });
        });
        dlg.show();
    }

    public void openWeighbridgeDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.black_room_card));
        int p = UiKit.dp(requireContext(), 16);
        box.setPadding(p, p, p, p);

        box.addView(UiKit.heading(requireContext(), "تذكرة الميزان البسكول الرقمية"));
        EditText etOrd = UiKit.textInput(requireContext(), "رقم الطلب / الفاتورة (اختياري)");
        EditText etPlate = UiKit.textInput(requireContext(), "رقم لوحة السيارة");
        EditText etGross = UiKit.numberInput(requireContext(), "الوزن القائم محمّل (كجم)");
        EditText etTare = UiKit.numberInput(requireContext(), "الوزن الفارغ (كجم)");
        Button btnSave = UiKit.goldButton(requireContext(), "اعتماد وحفظ تذكرة البسكول");

        box.addView(etOrd); box.addView(etPlate); box.addView(etGross); box.addView(etTare); box.addView(btnSave);
        AlertDialog dlg = new AlertDialog.Builder(requireContext()).setView(box).create();

        btnSave.setOnClickListener(v -> {
            String plate = etPlate.getText().toString().trim();
            double gross = FirebaseRepo.num(etGross.getText().toString(), 0);
            double tare = FirebaseRepo.num(etTare.getText().toString(), 0);
            double net = Math.max(0, gross - tare);
            if (plate.isEmpty() || net <= 0) { UiKit.toast(getContext(), "أدخل رقم السيارة وأوزان صحيحة"); return; }

            Map<String, Object> m = new HashMap<>();
            m.put("orderRef", etOrd.getText().toString().trim().replace("#", ""));
            m.put("plate", plate);
            m.put("grossKg", gross);
            m.put("tareKg", tare);
            m.put("netKg", net);
            m.put("netTons", net / 1000.0);
            m.put("issuedBy", FirebaseRepo.currentEmail());
            m.put("createdAt", FirebaseRepo.nowIso());

            FirebaseRepo.db().collection("weighbridge_tickets").add(m)
                    .addOnSuccessListener(ref -> {
                        dlg.dismiss();
                        UiKit.toast(getContext(), String.format(Locale.US, "تم حفظ التذكرة • الصافي: %,.0f كجم (%.3f طن)", net, net / 1000.0));
                    });
        });
        dlg.show();
    }
}
