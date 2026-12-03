rule VoucherOrderedAuditRule
when #eventType == "VOUCHER_ORDERED"
then ruleActions.logVoucherOrdered(#voucherId, #userId, #voucherPrice)

rule VoucherOrderedHighValueRule
when #highValueOrder == true
then ruleActions.flagHighValueOrder(#voucherId, #userId, #voucherPrice)

rule VoucherStatusChangedAuditRule
when #eventType == "VOUCHER_STATUS_CHANGED"
then ruleActions.logVoucherStatusChanged(#voucherId, #previousStatus, #newStatus)

rule VoucherCanceledRefundAuditRule
when #canceledWithRefund == true
then ruleActions.logRefundIssued(#voucherId, #userId, #refundAmount)

rule UserAccountStatusChangedAuditRule
when #eventType == "USER_ACCOUNT_STATUS_CHANGED"
then ruleActions.logUserAccountStatusChanged(#userId, #previousActive, #newActive)
