# Đặc tả API mở tài khoản trực tuyến (eKYC)

> **ĐÃ CŨ (8/10/2026): đây là bản nháp v1 do phía app đề xuất, BE đã chốt bản v3 khác khá nhiều. App ghép theo bản v3, không dùng file này nữa.**
> Tài liệu thật nằm ở repo BE: `D:\code\ebank-system\docs\api\` (`onboarding-ban-giao-fe.md` tóm tắt cho FE,
> `onboarding-api.md` v3 là đặc tả chính kèm bảng mã lỗi, `onboarding-api-curl.md` là lệnh curl mẫu).
> Giữ file này để tham khảo lịch sử.
>
> **Trạng thái cũ:** bản nháp do phía app đề xuất, chờ BE xem và chốt.
> Các phần phụ thuộc SDK GTEL (API 6, 7, 8) sẽ còn thay đổi khi có tài liệu SDK.

App HUST Bank cho khách mở tài khoản qua các bước:

```
Onboarding → OTP → Chụp CCCD → Quét chip NFC → Chụp khuôn mặt → Xác nhận thông tin → Tạo tài khoản đăng nhập → Thành công
```

## Mục lục

| # | Method | Đường dẫn | Màn hình | Cần token |
|---|---|---|---|---|
| 1 | GET | `/captcha` | Onboarding | Không |
| 2 | GET | `/terms` | Onboarding | Không |
| 3 | POST | `/onboarding/start` | Onboarding | Không |
| 4 | POST | `/onboarding/otp/verify` | OTP | Có |
| 5 | POST | `/onboarding/otp/resend` | OTP | Có |
| 6 | POST | `/onboarding/ekyc/id-card` | Chụp CCCD | Có |
| 7 | POST | `/onboarding/ekyc/nfc` | Quét chip NFC | Có |
| 8 | POST | `/onboarding/ekyc/face` | Chụp khuôn mặt | Có |
| 9 | POST | `/onboarding/ekyc/confirm` | Xác nhận thông tin | Có |
| 10 | GET | `/onboarding/username/check` | Tạo tài khoản (không bắt buộc) | Có |
| 11 | POST | `/onboarding/register` | Tạo tài khoản | Có |

---

## Quy ước chung

### Địa chỉ và header

- Tiền tố: `https://<host>/api/v1`. Chỉ dùng HTTPS.
- Header app gửi kèm mọi request:

| Header | Ví dụ | Ghi chú |
|---|---|---|
| `Content-Type` | `application/json` | API tải ảnh dùng `multipart/form-data` |
| `Accept-Language` | `vi` | `message` trong lỗi trả về theo ngôn ngữ này |
| `X-Request-Id` | `7f3c1e2a-...` | UUID mới cho mỗi request, dùng để tra log |
| `X-Device-Id` | `a1b2c3...` | Mã thiết bị do app tự sinh, giữ cố định |
| `X-App-Version` | `1.0.0` | |
| `X-Onboarding-Token` | `eyJhbGci...` | Nhận từ API 3, gửi kèm mọi API sau đó |

### Hồ sơ và thứ tự các bước

API 3 tạo một **hồ sơ mở tài khoản** và trả về `onboardingToken`. Server lưu trạng thái của hồ sơ và **phải kiểm tra đúng thứ tự các bước**, không tin vào app:

```
STARTED → OTP_VERIFIED → ID_CARD_UPLOADED → NFC_VERIFIED → FACE_MATCHED → CONFIRMED → REGISTERED
```

- Gọi API không đúng bước (ví dụ chưa xác thực OTP mà gửi ảnh CCCD) thì trả lỗi `INVALID_STEP`.
- Cho phép làm lại bước eKYC (chụp lại CCCD, quét lại chip, chụp lại mặt) khi hồ sơ chưa `CONFIRMED`. Làm lại một bước thì các bước sau nó phải làm lại.
- Token có hạn dùng (đề xuất 30 phút tính từ lần gọi gần nhất). Sau `REGISTERED` thì token hết hiệu lực.

### Định dạng dữ liệu

- Ngày tháng: `yyyy-MM-dd` (ví dụ `1995-05-15`). App tự đổi sang `dd/MM/yyyy` khi hiển thị.
- Ảnh gửi lên: JPEG. Ảnh CCCD rộng tối đa 1600px, ảnh khuôn mặt rộng tối đa 720px (app đã cắt và thu nhỏ).
- Ảnh trả về: chuỗi base64 của JPEG/PNG, không kèm tiền tố `data:`.

### Thành công và lỗi

- Thành công: HTTP `200`, body là dữ liệu trả về (không bọc thêm lớp ngoài).
- Lỗi: HTTP `4xx`/`5xx`, body luôn theo dạng:

```json
{
  "code": "OTP_INVALID",
  "message": "Mã OTP không đúng. Bạn còn 3 lần thử.",
  "details": { "remainingAttempts": 3 }
}
```

| Trường | Ý nghĩa |
|---|---|
| `code` | Mã lỗi cố định, app dựa vào đây để xử lý |
| `message` | Câu tiếng Việt, **app hiện thẳng cho khách**, nên viết dễ hiểu, không lộ thông tin kỹ thuật |
| `details` | Không bắt buộc, dữ liệu thêm tùy lỗi |

### Lỗi dùng chung cho mọi API

| HTTP | `code` | Khi nào | App xử lý |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | Dữ liệu sai định dạng. `details.fields` ghi lỗi từng trường | Hiện lỗi dưới từng ô nhập |
| 401 | `ONBOARDING_TOKEN_INVALID` | Thiếu token hoặc token sai | Về màn Onboarding |
| 401 | `ONBOARDING_EXPIRED` | Hồ sơ hết hạn | Báo "Phiên đã hết hạn" rồi về màn Onboarding |
| 409 | `INVALID_STEP` | Gọi không đúng thứ tự bước. `details.currentStep` là bước hiện tại | Đưa khách về đúng bước |
| 429 | `TOO_MANY_REQUESTS` | Gọi quá nhiều. `details.retryAfterSeconds` | Hiện `message` |
| 5xx | `SERVER_ERROR` | Lỗi hệ thống | Báo "Hệ thống đang bận, vui lòng thử lại" |

Ví dụ `VALIDATION_ERROR`:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Thông tin chưa hợp lệ.",
  "details": {
    "fields": {
      "email": "Email không đúng định dạng.",
      "phone": "Số điện thoại không hợp lệ."
    }
  }
}
```

---

## 1. Lấy captcha

`GET /captcha`

Màn Onboarding gọi khi mở màn, khi bấm nút đổi captcha, và khi API 3 báo sai captcha.

**Request:** không có body.

**Response 200**

```json
{
  "captchaId": "c_8f2a91d0",
  "imageBase64": "iVBORw0KGgoAAAANSUhEUgAA...",
  "expiresInSeconds": 120
}
```

| Trường | Kiểu | Ghi chú |
|---|---|---|
| `captchaId` | string | Gửi lại trong API 3 |
| `imageBase64` | string | Ảnh PNG, đề xuất 5 ký tự, bỏ các ký tự dễ nhầm (0/O, 1/I/L) |
| `expiresInSeconds` | number | |

Mỗi captcha chỉ dùng được một lần, kể cả khi nhập sai.

---

## 2. Lấy điều khoản

`GET /terms`

**Request:** không có body.

**Response 200**

```json
{
  "version": "2026.09",
  "title": "Điều khoản và điều kiện mở tài khoản",
  "content": "1. Phạm vi áp dụng\n..."
}
```

| Trường | Kiểu | Ghi chú |
|---|---|---|
| `version` | string | App gửi lại trong API 3 để lưu khách đã đồng ý bản nào |
| `content` | string | Văn bản thuần, xuống dòng bằng `\n` |

---

## 3. Bắt đầu mở tài khoản

`POST /onboarding/start`

Tạo hồ sơ mới và gửi OTP qua SMS đến số điện thoại.

**Request**

```json
{
  "email": "nguyenvanan@example.com",
  "phone": "0912345678",
  "misCode": "NV1234",
  "captchaId": "c_8f2a91d0",
  "captchaAnswer": "K7M2P",
  "termsVersion": "2026.09"
}
```

| Trường | Kiểu | Bắt buộc | Quy tắc (app đang kiểm tra, server kiểm tra lại) |
|---|---|---|---|
| `email` | string | Có | Định dạng email |
| `phone` | string | Có | 10 số, bắt đầu bằng `03`, `05`, `07`, `08`, `09` |
| `misCode` | string \| null | Không | Mã nhân viên giới thiệu, 4–10 ký tự chữ in hoa/số |
| `captchaId` | string | Có | Từ API 1 |
| `captchaAnswer` | string | Có | Không phân biệt hoa thường |
| `termsVersion` | string | Có | Từ API 2 |

**Response 200**

```json
{
  "onboardingToken": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresInSeconds": 1800,
  "otp": {
    "maskedPhone": "091****678",
    "length": 6,
    "expiresInSeconds": 300,
    "resendAfterSeconds": 60,
    "maxAttempts": 5
  }
}
```

| Trường | Ghi chú |
|---|---|
| `onboardingToken` | Gửi trong header `X-Onboarding-Token` ở các API sau |
| `otp.length` | Số ô nhập OTP (hiện là 6) |
| `otp.resendAfterSeconds` | Thời gian đếm ngược trước khi cho gửi lại (hiện là 60) |
| `otp.maxAttempts` | Số lần nhập sai tối đa (hiện là 5) |

**Lỗi riêng**

| HTTP | `code` | Khi nào | App xử lý |
|---|---|---|---|
| 400 | `CAPTCHA_INVALID` | Sai hoặc hết hạn captcha | Gọi lại API 1, xóa ô captcha |
| 400 | `MIS_CODE_NOT_FOUND` | Mã MIS không tồn tại | Hiện lỗi dưới ô MIS |
| 400 | `TERMS_VERSION_OUTDATED` | Điều khoản đã có bản mới | Gọi lại API 2, bắt khách tích lại |
| 409 | `PHONE_ALREADY_REGISTERED` | SĐT đã là khách hàng | Hiện `message` (xem mục Câu hỏi cần chốt) |
| 429 | `TOO_MANY_REQUESTS` | Một SĐT hoặc thiết bị gửi quá nhiều lần | Hiện `message` |

---

## 4. Xác thực OTP

`POST /onboarding/otp/verify`

App tự gọi khi khách nhập đủ 6 số.

**Request**

```json
{
  "otp": "123456"
}
```

**Response 200**

```json
{
  "step": "OTP_VERIFIED"
}
```

**Lỗi riêng**

| HTTP | `code` | `details` | App xử lý |
|---|---|---|---|
| 400 | `OTP_INVALID` | `{ "remainingAttempts": 3 }` | Xóa ô nhập, hiện "Mã OTP không đúng. Bạn còn 3 lần thử." |
| 400 | `OTP_EXPIRED` | | Hiện `message`, gợi ý gửi lại mã |
| 429 | `OTP_LOCKED` | | Khóa ô nhập, chỉ cho bấm "Gửi lại mã" |

Quy tắc hiện tại của app: sai 5 lần thì khóa, gửi lại mã mới thì số lần thử về lại 5.

---

## 5. Gửi lại OTP

`POST /onboarding/otp/resend`

**Request:** body rỗng `{}`.

**Response 200**

```json
{
  "otp": {
    "maskedPhone": "091****678",
    "length": 6,
    "expiresInSeconds": 300,
    "resendAfterSeconds": 60,
    "maxAttempts": 5
  }
}
```

Mã cũ hết hiệu lực ngay khi gửi mã mới.

**Lỗi riêng**

| HTTP | `code` | `details` | App xử lý |
|---|---|---|---|
| 429 | `OTP_RESEND_TOO_SOON` | `{ "retryAfterSeconds": 25 }` | Chạy lại đồng hồ đếm ngược theo số giây này |
| 429 | `OTP_RESEND_LIMIT` | | Vượt số lần gửi trong ngày. Hiện `message` |

---

## 6. Tải ảnh CCCD 2 mặt (OCR)

`POST /onboarding/ekyc/id-card` · `multipart/form-data`

Server đọc chữ trên ảnh (OCR). Kết quả dùng để mở khóa chip ở bước 7: SDK đọc chip cần **số CCCD, ngày sinh, ngày hết hạn**.

**Request**

| Part | Kiểu | Ghi chú |
|---|---|---|
| `front` | file JPEG | Ảnh mặt trước, đã cắt theo khung thẻ |
| `back` | file JPEG | Ảnh mặt sau |

```
POST /api/v1/onboarding/ekyc/id-card
Content-Type: multipart/form-data; boundary=----X

------X
Content-Disposition: form-data; name="front"; filename="front.jpg"
Content-Type: image/jpeg

<dữ liệu ảnh>
------X
Content-Disposition: form-data; name="back"; filename="back.jpg"
Content-Type: image/jpeg

<dữ liệu ảnh>
------X--
```

**Response 200**

```json
{
  "step": "ID_CARD_UPLOADED",
  "idNumber": "001095012345",
  "fullName": "NGUYỄN VĂN AN",
  "dateOfBirth": "1995-05-15",
  "expiryDate": "2035-05-15"
}
```

| Trường | Ghi chú |
|---|---|
| `idNumber` | 12 số. Dùng để mở khóa chip |
| `dateOfBirth` | Dùng để mở khóa chip |
| `expiryDate` | Dùng để mở khóa chip. CCCD không thời hạn thì trả `null` |
| `fullName` | Không bắt buộc, app chưa dùng |

Nếu SDK GTEL đọc được mã MRZ ở mặt sau thì app có thể lấy 3 thông tin trên ngay trên máy. Khi đó API này chỉ còn dùng để lưu ảnh.

**Lỗi riêng**

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | `IMAGE_QUALITY_LOW` | Ảnh mờ, lóa, thiếu góc. `details.side`: `FRONT` hoặc `BACK` |
| 400 | `NOT_ID_CARD` | Không nhận ra CCCD gắn chip. `details.side` |
| 400 | `ID_CARD_SIDES_MISMATCH` | Mặt trước và mặt sau không cùng một thẻ |
| 400 | `ID_CARD_EXPIRED` | Thẻ đã hết hạn |
| 409 | `ID_ALREADY_REGISTERED` | Số CCCD này đã mở tài khoản |

App xử lý chung: hiện `message`. Nếu có `details.side` thì mở lại camera chụp đúng mặt đó.

---

## 7. Gửi dữ liệu chip CCCD (NFC)

`POST /onboarding/ekyc/nfc`

App đọc chip bằng SDK GTEL rồi gửi dữ liệu **thô** lên. Server phải tự **kiểm tra chữ ký số của chip** (Passive Authentication với chứng thư của Bộ Công an) để phát hiện thẻ giả, không tin vào kết quả app tự đọc.

> Định dạng request bên dưới là đề xuất, sẽ sửa theo đúng dữ liệu SDK GTEL trả ra. Nếu SDK tự gửi dữ liệu lên server GTEL thì request chỉ cần mã giao dịch GTEL (xem mục Câu hỏi cần chốt).

**Request**

```json
{
  "sod": "d4IHsjCCB64GCSqGSIb3DQEHAqCCB58wggebAgEDMQ8w...",
  "dataGroups": {
    "DG1": "YV1fH1oxMDAxMDk1MDEyMzQ1...",
    "DG2": "dYIwn39hgjCaAgEBf2CCMJK...",
    "DG13": "bYIBtTCCAbECAQEwFAYTK...",
    "DG14": "boIBjjGCAYowDQYIBACP...",
    "DG15": null
  },
  "activeAuthentication": {
    "challenge": "a1b2c3d4e5f60718",
    "signature": "3045022100..."
  }
}
```

| Trường | Ghi chú |
|---|---|
| `sod` | Base64 của file SOD (chứa chữ ký số) |
| `dataGroups.DG1` | Base64, thông tin MRZ |
| `dataGroups.DG2` | Base64, ảnh chân dung |
| `dataGroups.DG13` | Base64, thông tin công dân (họ tên, quê quán, thường trú...) |
| `dataGroups.DG14`, `DG15` | Base64, dùng cho xác thực chip. Có thể `null` tùy thẻ |
| `activeAuthentication` | Không bắt buộc, tùy SDK có hỗ trợ không |

**Response 200**

Trả đúng các trường màn "Xác nhận thông tin" đang hiển thị:

```json
{
  "step": "NFC_VERIFIED",
  "citizen": {
    "idNumber": "001095012345",
    "oldIdNumber": "013456789",
    "fullName": "NGUYỄN VĂN AN",
    "dateOfBirth": "1995-05-15",
    "gender": "MALE",
    "nationality": "Việt Nam",
    "ethnicity": "Kinh",
    "placeOfOrigin": "Xã Tân Hòa, Huyện Quốc Oai, Hà Nội",
    "placeOfResidence": "Số 12 ngõ 34 Trần Thái Tông, Phường Dịch Vọng, Quận Cầu Giấy, Hà Nội",
    "issueDate": "2021-08-10",
    "expiryDate": "2035-05-15",
    "portraitBase64": "/9j/4AAQSkZJRgABAQAAAQABAAD..."
  }
}
```

| Trường | Kiểu | Ghi chú |
|---|---|---|
| `oldIdNumber` | string \| null | Số CMND cũ, không có thì `null` |
| `gender` | `MALE` \| `FEMALE` | App hiện "Nam"/"Nữ" |
| `expiryDate` | string \| null | CCCD không thời hạn thì `null` |
| `portraitBase64` | string | Ảnh chân dung trong chip. App hiện ở màn Chụp khuôn mặt và Xác nhận |

Server lưu lại dữ liệu chip (đặc biệt ảnh chân dung) trong hồ sơ để dùng ở bước 8 và bước 11.

**Lỗi riêng**

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | `CHIP_DATA_INVALID` | Dữ liệu chip hỏng hoặc thiếu |
| 400 | `CHIP_SIGNATURE_INVALID` | Chữ ký số không hợp lệ, nghi thẻ giả |
| 400 | `CHIP_OCR_MISMATCH` | Số CCCD trong chip khác số đọc được từ ảnh ở bước 6 |
| 400 | `ID_CARD_EXPIRED` | Thẻ đã hết hạn |
| 400 | `AGE_NOT_ELIGIBLE` | Chưa đủ tuổi mở tài khoản trực tuyến |
| 409 | `ID_ALREADY_REGISTERED` | Số CCCD này đã mở tài khoản |

App xử lý chung: hiện `message` ở trạng thái lỗi của màn quét chip, cho bấm "Thử lại".

---

## 8. So khớp khuôn mặt

`POST /onboarding/ekyc/face` · `multipart/form-data`

Server so ảnh khuôn mặt khách vừa chụp với **ảnh chân dung trong chip đã lưu ở bước 7**. App **không** gửi ảnh chip lên, và app không tự quyết định kết quả khớp hay không.

**Request**

| Part | Kiểu | Bắt buộc | Ghi chú |
|---|---|---|---|
| `selfie` | file JPEG | Có | Ảnh khuôn mặt, đã cắt quanh khung oval |
| `liveness` | string (JSON) | Chưa | Dữ liệu kiểm tra người thật (chớp mắt, quay đầu...) do SDK sinh ra. Định dạng tùy SDK GTEL |

**Response 200**

Khớp:

```json
{
  "step": "FACE_MATCHED",
  "isMatch": true,
  "remainingAttempts": 5
}
```

Không khớp (vẫn trả `200`, vì đây là kết quả chứ không phải lỗi):

```json
{
  "step": "NFC_VERIFIED",
  "isMatch": false,
  "remainingAttempts": 3
}
```

| Trường | Ghi chú |
|---|---|
| `isMatch` | `true` thì app chuyển sang màn Xác nhận |
| `remainingAttempts` | Số lần còn được thử. App hiện "Khuôn mặt chưa khớp... (còn 3 lần)" |

Số lần thử **phải do server đếm** theo hồ sơ (đề xuất tối đa 5 lần). App không trả về độ giống (`score`) cho khách.

**Lỗi riêng**

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | `FACE_NOT_FOUND` | Không thấy khuôn mặt trong ảnh |
| 400 | `MULTIPLE_FACES` | Có nhiều khuôn mặt |
| 400 | `FACE_QUALITY_LOW` | Ảnh tối, mờ, bị che (kính, khẩu trang) |
| 400 | `LIVENESS_FAILED` | Không qua kiểm tra người thật. Có tính vào số lần thử |
| 429 | `FACE_LOCKED` | Hết số lần thử. App khóa nút chụp, hiện `message` (ví dụ hướng dẫn liên hệ tổng đài) |

Các lỗi `400` về chất lượng ảnh **không** tính vào số lần thử.

---

## 9. Xác nhận thông tin

`POST /onboarding/ekyc/confirm`

Khách đã xem thông tin đọc từ chip và tích "Tôi xác nhận các thông tin trên là chính xác".

**Request**

```json
{
  "confirmed": true
}
```

**Response 200**

```json
{
  "step": "CONFIRMED",
  "suggestedUsername": "0912345678"
}
```

| Trường | Ghi chú |
|---|---|
| `suggestedUsername` | Không bắt buộc. Tên đăng nhập gợi ý, hiện app đang dùng số điện thoại |

Sau bước này khách không quay lại các bước eKYC được nữa.

---

## 10. Kiểm tra tên đăng nhập (không bắt buộc)

`GET /onboarding/username/check?username=nguyenvanan95`

Giúp app báo "tên đã có người dùng" ngay khi khách gõ xong, không phải đợi bấm "Hoàn tất". Nếu không làm API này thì API 11 vẫn phải trả lỗi `USERNAME_TAKEN`.

**Response 200**

```json
{
  "username": "nguyenvanan95",
  "available": false
}
```

Nên giới hạn tần suất gọi để tránh bị dò danh sách tên đăng nhập.

---

## 11. Tạo tài khoản đăng nhập

`POST /onboarding/register`

**Request**

```json
{
  "username": "nguyenvanan95",
  "password": "Matkhau@2026"
}
```

| Trường | Quy tắc hiện tại của app (chờ BE chốt) |
|---|---|
| `username` | 6–20 ký tự. Chữ thường không dấu, số, dấu `.` và `_`. Ký tự đầu và cuối là chữ hoặc số |
| `password` | 8–20 ký tự. Có ít nhất 1 chữ hoa, 1 chữ thường, 1 số, 1 ký tự đặc biệt. Không chứa tên đăng nhập |

**Response 200**

```json
{
  "step": "REGISTERED",
  "username": "nguyenvanan95",
  "fullName": "NGUYỄN VĂN AN",
  "accountNumber": "19031234567890"
}
```

| Trường | Ghi chú |
|---|---|
| `username` | Màn "Đăng ký thành công" hiện trường này |
| `fullName`, `accountNumber` | Không bắt buộc, chờ chốt có hiển thị không |

Nếu chốt cho khách vào thẳng app sau khi đăng ký (không đăng nhập lại) thì trả thêm `accessToken`, `refreshToken`, `expiresInSeconds`.

**Lỗi riêng**

| HTTP | `code` | Khi nào | App xử lý |
|---|---|---|---|
| 400 | `USERNAME_INVALID` | Tên sai quy tắc | Hiện lỗi dưới ô tên đăng nhập |
| 400 | `PASSWORD_WEAK` | Mật khẩu không đủ điều kiện | Hiện lỗi dưới ô mật khẩu |
| 409 | `USERNAME_TAKEN` | Tên đã có người dùng | Hiện lỗi dưới ô tên đăng nhập |

---

## Bảo mật và dữ liệu cá nhân

- Số CCCD, dữ liệu chip, ảnh CCCD, ảnh khuôn mặt là **dữ liệu cá nhân nhạy cảm** (Nghị định 13/2023/NĐ-CP): không ghi ra log (kể cả log request/response), mã hóa khi lưu, có thời hạn lưu và xóa hồ sơ bỏ dở.
- Mọi quy tắc kiểm tra ở app chỉ để báo lỗi nhanh cho khách. **Server phải kiểm tra lại toàn bộ.**
- Kết quả eKYC (chip thật, khuôn mặt khớp, người thật) chỉ được quyết định ở server.
- Giới hạn tần suất theo số điện thoại, thiết bị và IP cho API 1, 3, 5, 10.
- Mật khẩu chỉ gửi qua HTTPS, server lưu dạng băm (bcrypt/argon2), không bao giờ trả lại.

## Câu hỏi cần chốt với BE

1. **SDK GTEL gửi dữ liệu thẳng lên server GTEL hay qua BE?** Nếu thẳng lên GTEL thì API 6, 7, 8 đổi thành "app gửi mã giao dịch GTEL, BE tự hỏi GTEL kết quả".
2. **Đăng ký xong có tự đăng nhập không?** Có thì API 11 trả token. Không thì app cần thêm màn Đăng nhập.
3. **Có trả số tài khoản ngay ở API 11 không**, để hiện ở màn Thành công?
4. **Khách đã có tài khoản** (trùng SĐT ở API 3, trùng CCCD ở API 6/7): chỉ báo lỗi, hay chuyển sang màn Đăng nhập / Quên mật khẩu?
5. **Chốt các quy tắc:** tên đăng nhập, mật khẩu, mã MIS, OTP (6 số, hết hạn 5 phút, đếm ngược 60 giây, sai tối đa 5 lần), khuôn mặt (sai tối đa 5 lần), tuổi tối thiểu.
6. **Mật khẩu có cần mã hóa thêm ở app** (ví dụ RSA bằng khóa công khai của server) ngoài HTTPS không?
7. **Khách thoát app giữa chừng** thì có cho làm tiếp hồ sơ cũ không? Nếu có thì cần thêm API lấy trạng thái hồ sơ.
8. **Định dạng response:** BE có quy ước bọc chung (ví dụ `{ code, message, data }`) không? Nếu có, app sẽ theo quy ước của BE.
