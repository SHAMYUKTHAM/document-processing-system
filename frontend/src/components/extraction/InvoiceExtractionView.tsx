import type { InvoiceExtractedData, InvoiceLineItem } from '../../types'

const displayValue = (val?: string | number | null): string => {
  if (val === null || val === undefined || String(val).trim() === '') {
    return 'Not available'
  }
  return String(val)
}

const displayMoney = (val?: number | string | null, currency?: string | null): string => {
  if (val === null || val === undefined || String(val).trim() === '') {
    return 'Not available'
  }
  return currency ? `${currency} ${val}` : String(val)
}

const FieldItem = ({ label, value }: { label: string; value: string }) => {
  const unavailable = value === 'Not available'
  return (
    <div>
      <span className="text-xs text-[#64748B] dark:text-slate-400 block">{label}</span>
      <span
        className={`text-sm font-medium break-words ${
          unavailable
            ? 'text-[#64748B]/70 dark:text-slate-500 italic font-normal'
            : 'text-[#0F172A] dark:text-white'
        }`}
      >
        {value}
      </span>
    </div>
  )
}

export const InvoiceExtractionView = ({ data }: { data: InvoiceExtractedData }) => {
  const lineItems: InvoiceLineItem[] = Array.isArray(data.lineItems) ? data.lineItems : []

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 p-4 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
        <FieldItem label="Invoice Number" value={displayValue(data.invoiceNumber)} />
        <FieldItem label="Invoice Date" value={displayValue(data.invoiceDate)} />
        <FieldItem label="Due Date" value={displayValue(data.dueDate)} />
        <FieldItem label="Vendor Name" value={displayValue(data.vendorName)} />
        <FieldItem label="Vendor Tax ID" value={displayValue(data.vendorTaxId)} />
        <FieldItem label="Vendor Address" value={displayValue(data.vendorAddress)} />
        <FieldItem label="Customer Name" value={displayValue(data.customerName)} />
        <FieldItem label="Customer Address" value={displayValue(data.customerAddress)} />
        <FieldItem label="Payment Terms" value={displayValue(data.paymentTerms)} />
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Currency</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {displayValue(data.currency)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Subtotal</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {displayMoney(data.subtotal, data.currency)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-white dark:bg-slate-900 border border-[#E2E8F0] dark:border-slate-800">
          <span className="text-xs text-[#64748B] dark:text-slate-400 block">Tax</span>
          <span className="text-base font-semibold text-[#0F172A] dark:text-white">
            {displayMoney(data.taxAmount, data.currency)}
          </span>
        </div>
        <div className="p-3.5 rounded-xl bg-[#EFF6FF] dark:bg-blue-950/40 border border-[#BFDBFE] dark:border-blue-900">
          <span className="text-xs text-[#1D4ED8] dark:text-blue-300 block font-medium">Total</span>
          <span className="text-base font-bold text-[#0F172A] dark:text-white">
            {displayMoney(data.totalAmount, data.currency)}
          </span>
        </div>
      </div>

      {lineItems.length > 0 && (
        <div className="overflow-x-auto rounded-xl border border-[#E2E8F0] dark:border-slate-800 bg-white dark:bg-slate-900">
          <table className="w-full text-left border-collapse min-w-[520px]">
            <thead>
              <tr className="border-b border-[#E2E8F0] dark:border-slate-800 bg-[#F8FAFC] dark:bg-slate-800/50">
                <th className="py-2.5 px-3.5 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400">
                  Description
                </th>
                <th className="py-2.5 px-3.5 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Qty
                </th>
                <th className="py-2.5 px-3.5 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Unit Price
                </th>
                <th className="py-2.5 px-3.5 text-xs font-semibold uppercase text-[#64748B] dark:text-slate-400 text-right">
                  Amount
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800 text-sm">
              {lineItems.map((item, idx) => (
                <tr key={idx}>
                  <td className="py-2.5 px-3.5 text-[#0F172A] dark:text-slate-200">
                    {displayValue(item.description)}
                  </td>
                  <td className="py-2.5 px-3.5 text-right text-[#64748B] dark:text-slate-400">
                    {displayValue(item.quantity)}
                  </td>
                  <td className="py-2.5 px-3.5 text-right text-[#64748B] dark:text-slate-400">
                    {displayValue(item.unitPrice)}
                  </td>
                  <td className="py-2.5 px-3.5 text-right font-medium text-[#0F172A] dark:text-white">
                    {displayValue(item.amount)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
