import assert from 'node:assert/strict'
import { createHmac } from 'node:crypto'
import { test } from 'node:test'
import { LalamoveProvider, lalamoveStage } from './lalamove.mjs'

test('Lalamove quote and dispatch sign the exact Sandbox request body', async () => {
  const clock = () => Date.parse('2026-12-01T08:00:00Z')
  const expectedDomain = 'https://rest.sandbox.lalamove.com'
  const calls = []
  const provider = new LalamoveProvider({
    key: 'fixture-key', secret: 'fixture-secret', clock,
    request: async (url, request) => {
      const endpoint = new URL(url)
      assert.equal(endpoint.origin, expectedDomain)
      assert.equal(request.headers.Market, 'VN')
      const message = clock() + '\r\nPOST\r\n' + endpoint.pathname + '\r\n\r\n' + request.body
      const digest = createHmac('sha256', 'fixture-secret').update(message).digest('hex')
      assert.equal(request.headers.Authorization, 'hmac fixture-key:' + clock() + ':' + digest)
      const { data } = JSON.parse(request.body)
      calls.push(data)
      if (endpoint.pathname === '/v3/quotations') return Response.json({
        data: { quotationId: 'Q1', stops: [{ stopId: 'P1' }, { stopId: 'P2' }],
          priceBreakdown: { total: '20000', currency: 'VND' }, distance: { value: '2500', unit: 'm' },
          expiresAt: new Date(clock() + 60000).toISOString() },
      })
      assert.equal(endpoint.pathname, '/v3/orders')
      return Response.json({ data: { orderId: 'O1' } })
    },
  })
  const a = { address: 'Quán', latitude: 10.77, longitude: 106.69 }
  const b = { address: 'Khách', latitude: 10.78, longitude: 106.71 }
  const quote = await provider.quote(a, b)
  assert.equal(quote.fee, 20000)
  assert.equal(quote.distanceKm, 2.5)
  assert.deepEqual(calls[0].stops[0], { address: 'Quán', coordinates: { lat: '10.77', lng: '106.69' } })
  assert.deepEqual(await provider.dispatch({
    quote, pickupName: 'Quán', pickupPhone: '0910000000',
    deliveryName: 'Khách', deliveryPhone: '0920000000', note: 'Gọi trước', cod: 0,
  }), { shipmentId: 'O1' })
  assert.equal(calls[1].recipients[0].remarks, 'Gọi trước')
  assert.equal(calls[1].recipients[0].stopId, 'P2')
  await assert.rejects(provider.dispatch({ cod: 70000 }), { status: 409 })
  assert.equal(calls.length, 2)
  assert.equal(lalamoveStage('COMPLETED'), 'DELIVERED')
  assert.equal(lalamoveStage('EXPIRED'), null)
})


test('normalizes domestic and international Vietnam contacts before making a request', () => {
  const provider = new LalamoveProvider({ key: 'fixture-key', secret: 'fixture-secret' })
  assert.equal(provider.phone('091 234 5678', 'SĐT người gửi'), '+84912345678')
  assert.equal(provider.phone('84912345678', 'SĐT người nhận'), '+84912345678')
  assert.equal(provider.phone('+84 (91) 234-5678', 'SĐT người nhận'), '+84912345678')
  assert.throws(() => provider.phone('09123', 'SĐT người nhận'), { status: 400, message: /SĐT người nhận/ })
})
