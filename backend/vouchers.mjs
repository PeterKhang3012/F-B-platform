import { integer, reject, text } from './domain.mjs'

export function voucherCode(value) {
  const code = text(value, 'Mã voucher', 40).toUpperCase()
  if (!/^[A-Z0-9_-]+$/.test(code)) reject('Mã voucher chỉ gồm chữ, số, dấu gạch ngang hoặc gạch dưới')
  return code
}

export function voucherFields(body) {
  if (!['PERCENT', 'FIXED_AMOUNT'].includes(body.type)) reject('Loại voucher không hợp lệ')
  return {
    code: voucherCode(body.code),
    description: typeof body.description === 'string' ? body.description.trim().slice(0, 200) : '',
    type: body.type,
    discountValue: integer(body.discountValue, 'Mức giảm', 1, body.type === 'PERCENT' ? 100 : 1_000_000_000),
    minOrderAmount: integer(body.minOrderAmount, 'Đơn tối thiểu'),
    maxDiscount: body.maxDiscount == null ? null : integer(body.maxDiscount, 'Giảm tối đa', 1),
    expiresAt: integer(body.expiresAt, 'Hạn dùng', 1, 8_640_000_000_000_000),
    usageLimit: integer(body.usageLimit, 'Giới hạn lượt dùng', 1),
  }
}

export function voucherDiscount(voucher, subtotal, now) {
  if (voucher.expiresAt <= now) reject('Voucher đã hết hạn', 409)
  if (voucher.timesUsed >= voucher.usageLimit) reject('Voucher đã hết lượt', 409)
  if (subtotal < voucher.minOrderAmount) reject('Đơn chưa đạt tối thiểu ' + voucher.minOrderAmount + 'đ', 409)
  const discount = voucher.type === 'PERCENT'
    ? Math.floor(subtotal * voucher.discountValue / 100)
    : voucher.discountValue
  return Math.min(discount, voucher.maxDiscount ?? subtotal, subtotal)
}
