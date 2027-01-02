// A port of the app's MessageParser.kt, Categorizer.kt and CaptureDedupe. Change them together.
(function (root) {
  const skip = [
    [/\b(?:otp|one[- ]time password)\b[^.]{0,40}?\b\d{4,8}\b|\b\d{4,8}\b[^.]{0,20}?\b(?:is|as)\s+(?:your\s+|the\s+)?(?:otp|one[- ]time)/i, 'Looks like a one time password'],
    [/\b(?:failed|unsuccessful|declined|could not be (?:processed|completed)|not (?:processed|successful)|insufficient)\b/i, 'The payment did not go through'],
    [/\b(?:will be|to be|shall be)\s+(?:debited|charged|deducted)\b|\bscheduled\b|\bmandate\b|\bwill be credited\b|\binitiated\b/i, 'A scheduled payment, not one that happened'],
    [/\bis due\b|\bdue (?:on|by|date)\b|\bdue amount\b|\bamount due\b|\btotal due\b|\bmin(?:imum)? due\b|\bbill (?:generated|is)\b|\be-?statement\b|\bstatement is\b/i, 'A bill or statement reminder'],
    [/\boffers?\b|\bcashback (?:up ?to|of up ?to)\b|\bget (?:up ?to|flat)\b|\bwin (?:up ?to|rs)\b|\bcongratulations?\b|\bpre-?approved\b|\bapply now\b|\bearn\b/i, 'Looks like an offer'],
  ];
  const requestRx = /\brequest(?:ed|s)?\b/i, strongRx = /\b(?:debited|credited|paid|received|sent|withdrawn|spent)\b/i;
  const amountRx = /\b(?:rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/gi;
  const bareAmountRx = /\b(?:debited|credited|paid|sent|received|withdrawn|spent)\s+(?:by|with|for|of)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\b/i;
  const balanceWords = ['bal', 'avl', 'avail', 'limit', 'outstanding', 'closing', 'total due', 'min due'];
  const debitRx = /\b(?:debited|debit|spent|paid|sent|withdrawn|withdrawal|purchase[d]?|transferred|deducted|payment of|thank you for using|used for|(?:txn|transaction)\s+(?:of|for)|dr\.?)\b/i;
  const creditRx = /\b(?:credited|received|deposited|refund(?:ed)?|reversed|cashback|added to|cr\.?)\b/i;
  const accountRx = /\b(?:a\/?c|acct|account|card)(?:\s*no\.?|\s*number)?\s*(?:ending(?:\s*with)?|\*+|x+)?\s*([0-9]{3,4})\b/i;
  const refRx = /(?:ref(?:erence)?(?:\s*(?:no|number|id))?|utr|rrn|txn\s*id)\.?\s*[:\-]?\s*([0-9]{8,16})|\bupi[:\s/]+([0-9]{9,14})/i;
  const upiRx = /\bupi\b|\bvpa\b|@[a-z]{2,}/i, modeRx = /\b(imps|neft|rtgs)\b/i, atmRx = /\batm\b/i;

  const stop = String.raw`(?:\s+(?:on|via|using|from|to|ref|upi|vpa|a\/c|acct|account|at|with|dated|for|bank|imps|neft|rtgs|credited|debited|not|if|call)\b|[.,;(]|\s*$)`;
  const name = String.raw`([A-Za-z0-9@][A-Za-z0-9 .&'@_\-]{1,40}?)`;
  const upTo = head => new RegExp(head + name + stop, 'i');
  const vpaNameRx = /\bvpa\s+[\w.\-]+@\w+\s*\(([^)]{2,40})\)/i;
  const upiSlashRx = /upi\/(?:p2m|p2a|p2p|cr|dr)?\/?\d{6,}\/([A-Za-z0-9 .&'\-]{2,40})/i;
  const toRx = upTo(String.raw`\b(?:paid to|sent to|transferred to|trf to|transfer to|to)\s+(?!a\/c\b|account\b|your\b|you\b|beneficiary\b|vpa\s)`);
  const toVpaRx = /\bto\s+vpa\s+([\w.\-]+)@\w+/i;
  const fromRx = upTo(String.raw`\b(?:received from|from)\s+(?!a\/c\b|account\b|your\b|you\b)`);
  const byRx = upTo(String.raw`\bby\s+(?!a\/c\b|account\b|your\b|you\b|neft\b|imps\b|rtgs\b|upi\b|transfer\b)`);
  const atRx = new RegExp(String.raw`\bat\s+(?!atm\b)([A-Za-z0-9][A-Za-z0-9 .&'_\-]{1,40}?)` + stop, 'i');
  const subjectCreditedRx = /[;,]\s*([A-Za-z0-9][A-Za-z0-9 .&'\-]{1,40}?)\s+credited\b/i;
  const infoRx = /\binfo[:\-]\s*([A-Za-z0-9\-/ ]{3,40})/i;
  const generic = ['bank', 'ac', 'account', 'you', 'your', 'upi', 'customer', 'user', 'wallet'];

  const number = t => { const n = Math.round(parseFloat(t.replace(/,/g, '')) * 100) / 100; return n > 0 ? n : null; };
  function findAmount(s) {
    for (const m of s.matchAll(amountRx)) {
      const before = s.slice(Math.max(0, m.index - 28), m.index).toLowerCase();
      if (!balanceWords.some(w => before.includes(w)) && number(m[1])) return number(m[1]);
    }
    const m = s.match(bareAmountRx);
    return m && number(m[1]);
  }
  function clean(raw) {
    if (raw == null) return null;
    let t = raw.trim().replace(/^(VPA|vpa) /, '').split('@')[0].replace(/^(?:upi|neft|imps|rtgs)[-/ ]/i, '');
    t = t.split('/')[0].replace(/\s+/g, ' ').replace(/^[ \-.,]+|[ \-.,]+$/g, '').replace(/\s+(?:upi|ref|refno|utr)\b.*$/i, '').trim();
    if (t.length < 2 || /^[\d ]+$/.test(t) || generic.includes(t.toLowerCase())) return null;
    return t.slice(0, 40).toUpperCase();
  }
  function counterparty(s, debit) {
    const rx = [vpaNameRx, upiSlashRx, ...(debit ? [toRx, toVpaRx, atRx, subjectCreditedRx] : [fromRx, byRx])];
    const found = rx.map(r => s.match(r)?.[1]);
    const info = s.match(infoRx)?.[1];
    if (info) found.push(info.trim().match(/^(?:upi|neft|imps|rtgs)-([^-]+)/i)?.[1] ?? info);
    for (const c of found) if (clean(c)) return clean(c);
    return null;
  }

  /** kind is 'sms' or 'app'. Returns {reason} when the message is left out. */
  function read(sender, body, kind) {
    const s = (sender + '. ' + body).replace(/\u20B9/g, ' Rs ').replace(/\s+/g, ' ').trim();
    const no = reason => ({ reason });
    if (s.length < 12) return no('Too short to be a payment message');
    for (const [rx, why] of skip) if (rx.test(s)) return no(why);
    if (requestRx.test(s) && !strongRx.test(s)) return no('A money request, not a payment');
    const amount = findAmount(s);
    if (!amount) return no('No payment amount found');
    const d = s.search(debitRx), c = s.search(creditRx);
    if (d < 0 && c < 0) return no('Could not tell if money went out or came in');
    const debit = d >= 0 && (c < 0 || d <= c);
    const account = s.match(accountRx)?.[1];
    const ref = s.match(refRx);
    const reference = ref ? ref[1] || ref[2] : '';
    const upi = upiRx.test(s), mode = s.match(modeRx)?.[0].toUpperCase(), atm = atmRx.test(s) && debit;
    const who = counterparty(s, debit);
    const description = atm ? 'ATM WITHDRAWAL' : who && upi ? 'UPI-' + who : who && mode ? mode + '-' + who : who ? who
      : mode ? mode + ' TRANSFER' : debit ? (upi ? 'UPI PAYMENT' : 'CARD OR BANK PAYMENT') : (upi ? 'UPI RECEIPT' : 'BANK CREDIT');
    if (kind === 'sms' && !(account || reference || upi || mode || atm)) return no('Looks like a personal message, not a bank alert');
    return { amount, debit, description, who, account, reference };
  }

  // Short keywords must match a whole word, longer ones only need to start one. "=" forces a whole word.
  const words = list => new RegExp(list.split(',').map(k => {
    const w = k.replace(/^=/, ''), e = w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    return k !== w || w.length <= 3 ? `\\b${e}\\b` : `\\b${e}`;
  }).join('|'), 'i');
  const investment = words('zerodha,groww,upstox,angel one,angelone,kite,coin,mutual fund,sip,nse,bse,cams,kfin,mf,ppf,nps,demat,smallcase,indmoney,iccl,nsccl,fixed deposit,recurring deposit,sovereign gold,paytm money,et money');
  const creditRules = [['Salary', 'salary,payroll,stipend,sal cr'], ['Interest', 'interest,int pd,int.pd'], ['Refund', 'refund,reversal,reversed,cashback']].map(([n, k]) => [n, words(k)]);
  const expenseRules = [
    ['Bank Charges', 'charges,chrg,penalty,annual fee,sms alert,min bal,gst'],
    ['Food & Dining', 'swiggy,zomato,restaurant,cafe,coffee,starbucks,dominos,pizza,mcdonald,kfc,burger,biryani,bakery,canteen,juice,tea,eatery,food,dhaba,hotel,=mess,tuck shop,tuckshop,snack,tiffin,cafeteria,kitchen,food court,foodcourt,refectory,bhavan,stall,sweets,icecream,ice cream,shawarma,chaat,paratha,dosa,idli'],
    ['Groceries', "bigbasket,blinkit,zepto,instamart,grofers,dmart,reliance fresh,supermarket,grocer,provision,nature's basket,more retail,vegetable,milk"],
    ['Transport', 'uber,ola,rapido,irctc,redbus,metro,fuel,petrol,diesel,hpcl,bpcl,iocl,indian oil,fastag,railway,bus,parking,cab'],
    ['Travel', 'makemytrip,goibibo,cleartrip,ixigo,indigo,air india,vistara,oyo,airline'],
    ['Shopping', 'amazon,flipkart,myntra,ajio,meesho,nykaa,decathlon,ikea,croma,reliance digital,lifestyle,westside,max fashion,shoppers stop,pantaloons'],
    ['Bills & Utilities', 'electricity,tneb,tangedco,bescom,water,gas,broadband,airtel,jio,vodafone,vi,bsnl,recharge,postpaid,prepaid,dth,tata play,act fibernet,bill pay,billdesk'],
    ['Entertainment', 'netflix,spotify,prime video,hotstar,youtube,bookmyshow,pvr,inox,steam,playstation,gaming,cinema,movie'],
    ['Health', 'pharmacy,apollo,medplus,hospital,clinic,1mg,pharmeasy,netmeds,diagnostic,medical,dental'],
    ['Education', 'tuition,college,university,udemy,coursera,course,exam,school,library,stationery,xerox'],
    ['Rent & Housing', 'rent,housing,maintenance,landlord,hostel fee,hostel rent,hostel due'],
    ['Insurance', 'insurance,lic,premium'],
    ['Cash Withdrawal', 'atm,cash wdl,cash withdrawal,nfs'],
  ].map(([n, k]) => [n, words(k)]);
  const categories = ['Investment', ...expenseRules.map(r => r[0]), 'Salary', 'Interest', 'Refund', 'Income', 'Transfers', 'Other'];

  function categorize(description, debit) {
    if (investment.test(description)) return 'Investment';
    if (!debit) return creditRules.find(r => r[1].test(description))?.[0] ?? 'Income';
    return expenseRules.find(r => r[1].test(description))?.[0] ?? (/\b(upi|neft|imps|rtgs)/i.test(description) ? 'Transfers' : 'Other');
  }

  const noise = new Set('upi neft imps rtgs ach nach pos ecom cr dr p2m p2a p2p payment pay paid to from by via ref txn na debit credit transfer mob mobile bank ltd pvt the and for chq atm mandate autopay trf inb ibl ybl axl apl oksbi okaxis okicici okhdfcbank paytm hdfcbank icici sbi axisbank ptsbi pthdfc ptaxis yapl fbl kotak idfcfirst federal indus freecharge postbank cnrb boi unionbank hdfc sbin utib icic yesb kkbk barb punb mrch merchant collect'.split(' '));
  function merchantKey(description) {
    const out = [];
    for (const t of description.toLowerCase().match(/[a-z]+/g) ?? []) {
      if (t.length < 3 || noise.has(t)) continue;
      if (out.at(-1) !== t) out.push(t);
      if (out.length === 2) break;
    }
    return out.join(' ');
  }

  function isDuplicate(seen, p, kind, time) {
    return seen.some(s => s.debit === p.debit && Math.abs(s.amount - p.amount) <= 0.005 && (
      (p.reference && s.reference === p.reference) || Math.abs(s.time - time) <= (s.kind !== kind ? 300000 : 90000)));
  }

  root.DayBook = { read, categorize, categories, merchantKey, isDuplicate };
})(globalThis);
