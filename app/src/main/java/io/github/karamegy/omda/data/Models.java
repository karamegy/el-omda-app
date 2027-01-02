package io.github.karamegy.omda.data;

import java.util.ArrayList;
import java.util.List;

public class Models {

    public static class Product {
        public String id = "";
        public String name = "";
        public String nameEn = "";
        public double price = 0;
        public double wholesalePrice = 0;
        public int wholesaleMinQty = 20;
        public String category = "";
        public String mediaUrl = "";
        public String mediaType = "image";
        public String minQty = "20 طن (حاوية)";
        public boolean isExport = false;

        public boolean isExportProduct() {
            return isExport || "export_feed".equals(category) || "export".equals(category);
        }

        public String displayName(boolean en) {
            return (en && nameEn != null && !nameEn.trim().isEmpty()) ? nameEn : (name != null ? name : "");
        }
    }

    public static class Category {
        public String id = "";
        public String name = "";
        public String nameEn = "";
        public String icon = "";

        public Category() {}
        public Category(String id, String name, String nameEn) {
            this.id = id;
            this.name = name;
            this.nameEn = nameEn;
        }

        public String displayName(boolean en) {
            return (en && nameEn != null && !nameEn.trim().isEmpty()) ? nameEn : (name != null ? name : id);
        }
    }

    public static class CartItem {
        public String id = "";
        public String name = "";
        public String nameEn = "";
        public double price = 0;
        public double wholesalePrice = 0;
        public int wholesaleMinQty = 20;
        public String mediaUrl = "";
        public int qty = 1;
    }

    public static class MarketPrice {
        public String id = "";
        public String nameAr = "";
        public String nameEn = "";
        public double price = 0;
        public String unit = "طن";
        public String trend = "stable";
        public String change = "ثبات";
        public String updatedAtLabel = "";

        public MarketPrice() {}
        public MarketPrice(String id, String ar, String en, double price, String unit, String trend, String change) {
            this.id = id; this.nameAr = ar; this.nameEn = en; this.price = price;
            this.unit = unit; this.trend = trend; this.change = change;
        }
    }

    public static class QualityCert {
        public String id = "";
        public String title = "";
        public String titleEn = "";
        public String certNo = "";
        public String protein = "";
        public String moisture = "";
        public String energy = "";
        public String aflatoxin = "< 5 ppb";
        public String fiber = "";
        public String ash = "";
        public String fat = "";

        public QualityCert() {}
        public QualityCert(String id, String title, String titleEn, String certNo, String protein, String moisture, String energy, String aflatoxin) {
            this.id = id; this.title = title; this.titleEn = titleEn; this.certNo = certNo;
            this.protein = protein; this.moisture = moisture; this.energy = energy; this.aflatoxin = aflatoxin;
        }
    }

    public static class ExportSpec {
        public String id = "";
        public String nameAr = "";
        public String nameEn = "";
        public String hsCode = "";
        public String protein = "";
        public String moisture = "";
        public String packagingAr = "";
        public String packagingEn = "";
        public String portsAr = "";
        public String portsEn = "";
        public int minOrderTons = 24;
        public double baseFobUsd = 400;

        public ExportSpec() {}
        public ExportSpec(String id, String nameAr, String nameEn, String hsCode, String protein, String moisture,
                          String packAr, String packEn, String portsAr, String portsEn, int moq, double fob) {
            this.id = id; this.nameAr = nameAr; this.nameEn = nameEn; this.hsCode = hsCode;
            this.protein = protein; this.moisture = moisture; this.packagingAr = packAr; this.packagingEn = packEn;
            this.portsAr = portsAr; this.portsEn = portsEn; this.minOrderTons = moq; this.baseFobUsd = fob;
        }
    }

    public static class ExportDoc {
        public String id = "";
        public String code = "";
        public String titleAr = "";
        public String titleEn = "";
        public String descAr = "";
        public String descEn = "";

        public ExportDoc() {}
        public ExportDoc(String id, String code, String titleAr, String titleEn, String descAr, String descEn) {
            this.id = id; this.code = code; this.titleAr = titleAr; this.titleEn = titleEn;
            this.descAr = descAr; this.descEn = descEn;
        }
    }

    public static class ExportSettings {
        public boolean enabled = true;
        public String heroTitleAr = "بوابة التصدير الدولي والصفقات الكبرى (B2B)";
        public String heroTitleEn = "International Export & Bulk Trade Portal (B2B)";
        public String heroDescAr = "تصدير أجود الأعلاف المصنعة، البرسيم الحجازي، الذرة الصفراء، وكسب الصويا من الموانئ المصرية للأسواق العربية والأفريقية والأوروبية.";
        public String heroDescEn = "Exporting premium feeds, alfalfa hay, yellow corn, and soybean meal from Egyptian ports globally.";
        public String portsBannerAr = "الإسكندرية • دمياط • العين السخنة";
        public String portsBannerEn = "Alexandria • Damietta • Sokhna";
        public String waPhone = "201114099799";
        public String directPhone = "+201114099799";
        public double defaultUsdRate = 50.5;
        public int cap20ft = 24;
        public int cap40hc = 27;
    }

    public static class PaymentConfig {
        public String beneficiaryName = "مؤسسة الإخلاص للأعلاف الطبيعية والحبوب";
        public String instapayIpa = "karamhamdy12@instapay";
        public String instapayLink = "";
        public String walletNumbers = "01114099799";
        public String walletProviders = "فودافون كاش / اتصالات كاش / WE Pay";
        public String transferNotes = "يرجى كتابة رقم الهاتف أو اسم العميل في ملاحظات التحويل وإرفاق صورة الإشعار.";
    }

    public static class OrderItem {
        public String id = "";
        public String name = "";
        public double price = 0;
        public int qty = 1;
    }

    public static class Order {
        public String id = "";
        public String userEmail = "";
        public String phone = "";
        public List<OrderItem> items = new ArrayList<>();
        public double subtotal = 0;
        public double wholesaleDiscount = 0;
        public String couponCode = "";
        public double couponDiscount = 0;
        public double total = 0;
        public String status = "قيد المراجعة والشحن";
        public String paymentType = "";
        public String paymentMethod = "";
        public String paymentStatus = "";
        public String transferRef = "";
        public String receiptUrl = "";
        public String rejectionReason = "";
        public String paidAt = "";
        public String verifiedBy = "";
        public double lat = 30.0444;
        public double lng = 31.2357;
        public String assignedVehicle = "غير محدد";
        public String assignedDriver = "غير محدد";
        public String date = "";
        public String createdAt = "";
        public double weighbridgeNetKg = 0;
        public String podRecipient = "";
        public String podSignature = "";
        public int customerRating = 0;

        public boolean isVerifiedPaid() {
            return "verified".equals(paymentStatus);
        }

        public boolean isRejectedPayment() {
            return "rejected".equals(paymentStatus);
        }

        public boolean isCreditOrder() {
            return "credit".equals(paymentMethod)
                    || "credit_unpaid".equals(paymentStatus)
                    || (paymentType != null && paymentType.contains("آجل"));
        }

        public boolean isCreditPendingApproval() {
            return isCreditOrder()
                    && !isRejectedPayment()
                    && !isVerifiedPaid()
                    && ("طلب آجل - بانتظار موافقة الإدارة".equals(status)
                        || (paymentType != null && paymentType.contains("بانتظار موافقة")));
        }

        /** True only when an approved, non-rejected credit order should count toward client credit debt. */
        public boolean countsTowardCreditDebt() {
            return isCreditOrder()
                    && !isRejectedPayment()
                    && !isVerifiedPaid()
                    && !isCreditPendingApproval();
        }

        public boolean isPendingReview() {
            return "pending_verification".equals(paymentStatus) || isCreditPendingApproval();
        }

        public boolean isElectronicTransfer() {
            return "instapay".equals(paymentMethod) || "wallet".equals(paymentMethod);
        }

        public boolean isCodUnpaid() {
            if ("cod".equals(paymentMethod) && "unpaid_cod".equals(paymentStatus)) return true;
            // Compatibility with legacy Web COD orders that omitted paymentMethod/paymentStatus
            return (paymentMethod == null || paymentMethod.isEmpty())
                    && !isVerifiedPaid()
                    && !isRejectedPayment()
                    && !isPendingReview()
                    && !isCreditOrder()
                    && paymentType != null
                    && paymentType.contains("عند الاستلام");
        }

        public boolean isDelivered() {
            return status != null && status.contains("تم التسليم");
        }

        public int totalUnitsCount() {
            if (items == null) return 0;
            int sum = 0;
            for (OrderItem oi : items) {
                sum += Math.max(1, oi.qty);
            }
            return sum;
        }

        public String paymentBadgeText() {
            if (isVerifiedPaid()) return "مدفوع ومعتمد";
            if (isRejectedPayment()) return "مرفوض - يرجى مراجعة الإدارة";
            if (isCreditPendingApproval()) return "آجل - بانتظار موافقة الإدارة";
            if (isPendingReview()) return "بانتظار مراجعة الدفع";
            if (isCodUnpaid()) return "دفع عند الاستلام - غير مسدد";
            if (isCreditOrder()) return "آجل - غير مسدد";
            return paymentType == null || paymentType.isEmpty() ? "حالة الدفع غير محددة" : paymentType;
        }

        public String paymentInvoiceText() {
            if (isVerifiedPaid()) return "مدفوع ومعتمد";
            if (isRejectedPayment()) return "مرفوض";
            if (isCreditPendingApproval()) return "آجل - بانتظار موافقة الإدارة";
            if (isPendingReview()) return "بانتظار التحقق";
            if (isCodUnpaid()) return "غير مسدد - عند الاستلام";
            if (isCreditOrder()) return "آجل - غير مسدد";
            return "غير مسدد";
        }
    }

    public static class RfqOrder {
        public String id = "";
        public String type = "";
        public String companyName = "";
        public String destination = "";
        public String quantity = "";
        public String incoterm = "FOB";
        public String phone = "";
        public String productTitle = "";
        public String userEmail = "";
        public String date = "";
        public String createdAt = "";
        public String status = "";
        public int exportStageStep = 1;
        public String containerNo = "";
        public String vesselName = "";
        public double quotedUsdPerTon = 0;
    }

    public static class CreditPayment {
        public String id = "";
        public String clientEmail = "";
        public double amount = 0;
        public String note = "";
        public String date = "";
        public String createdAt = "";
    }

    public static class Vehicle {
        public String id = "";
        public String plate = "";
        public String model = "";
        public String driver = "";
        public double lat = 30.0444;
        public double lng = 31.2357;
    }

    public static class UserAccount {
        public String email = "";
        public String name = "";
        public String role = "customer";
        public String phone = "";
        public double lat = 30.0444;
        public double lng = 31.2357;
        public double creditLimit = 50000;
    }

    public static class ChatMessage {
        public String id = "";
        public String userEmail = "";
        public String sender = "client";
        public String message = "";
        public String date = "";
        public String createdAt = "";
    }

    public static class AppNotification {
        public String id = "";
        public String title = "";
        public String body = "";
        public String date = "";
        public String createdAt = "";
    }

    public static class PriceAlert {
        public String commodity = "";
        public double targetPrice = 0;
    }
}
