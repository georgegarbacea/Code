// Compares our WebCrypto SigV4 with the reference `aws4` library for the IoT publish request.
import { createRequire } from 'node:module';
import { signRequest, awsEncode } from '../../geovila-service/src/sigv4.js';

const require = createRequire(import.meta.url);
const aws4 = require(process.env.AWS4_PATH || 'aws4');

const creds = { accessKeyId: 'ASIAEXAMPLEKEY', secretAccessKey: 'wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY', sessionToken: 'FwoGZXIvYXdzEXAMPLE+token/abc==' };
const host = 'a24u3z7zzwrtdl-ats.iot.eu-central-1.amazonaws.com';
const topic = '$aws/things/SAWZ600GW-001E5E0B02A0-IT700TX-001E5E09025C8D6F/shadow/update';
const path = '/topics/' + awsEncode(topic);
const query = 'qos=1';
const body = JSON.stringify({ state: { desired: { 11: { properties: { 'ep9:sIT600TH:SetHeatingSetpoint_x100': 1250 } } } } });
const now = new Date('2026-12-08T16:49:12Z');
const amzDate = '20261208T164912Z';

const ref = aws4.sign({
  host, method: 'POST', path: path + '?' + query, body, service: 'iotdata', region: 'eu-central-1',
  headers: { 'X-Amz-Date': amzDate, 'Content-Type': 'application/json' },
}, creds);

const mine = await signRequest({
  method: 'POST', host, path, query, body, region: 'eu-central-1', service: 'iotdata', creds, now,
  extraHeaders: { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body) },
});

console.log('ref :', ref.headers.Authorization);
console.log('mine:', mine.Authorization);
if (ref.headers.Authorization !== mine.Authorization) { console.error('MISMATCH'); process.exit(1); }
console.log('MATCH');
