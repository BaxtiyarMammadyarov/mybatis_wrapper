package az.cheweek.cheweek_my_batis.report.cashflow;

import az.cheweek.cheweek_my_batis.model.CashFlow;
import az.cheweek.cheweek_my_batis.model.CashItem;
import az.mbm.wapper.core.MyBatisQuery;
import az.mbm.wapper.core.SelectTable;
import az.mbm.wapper.model.Agg;
import az.mbm.wapper.model.Op;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.apache.ibatis.session.SqlSession;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

/**
 * CashFlow Report Service - MyBatis Fluent Builder ilə yazıldı
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CashFlowReportService {

    SqlSession sqlSession;

    /**
     * CashFlow report-u al filtrlər ilə
     */
    public Map<String, Object> getCashFlowReport(CashFlowRequestDto dto) {
        Map<String, Object> response = new HashMap<>();

        // Query qurun - MyBatisQuery ilə
        SelectTable result = MyBatisQuery
            .from(CashFlow.TABLE_NAME, "t")
            .select(
                "t." + CashFlow.ID,
                "t." + CashFlow.OPERATION_DATE,
                "t." + CashFlow.FK_ACCOUNT_ID,
                "t." + CashFlow.FK_COUNTER_AGENT_ID,
                "t." + CashFlow.FK_PAYMENT_ROOT_KEY,
                "t." + CashFlow.ACTION_TYPE,
                "t." + CashFlow.MAIN_TAX_TYPE,
                "t." + CashFlow.FK_CURRENCY_ID,
                "t." + CashFlow.TOTAL_PRICE,
                "t." + CashFlow.TOTAL_PRICE_IN,
                "t." + CashFlow.TOTAL_PRICE_OUT,
                "t." + CashFlow.TOTAL_PRICE_LOCAL
            )
            // LEFT JOIN - .on() sonra .done() çağırmalı
            .leftJoin(CashItem.TABLE_NAME, "t1",
                "t." + CashFlow.FK_CASH_ITEM_ID,
                "t1." + CashItem.ID)
            .done()

            // Filterləri əlavə et - Op.GREATER_THAN_OR_EQUAL, Op.LESS_THAN_OR_EQUAL
            .filter("t." + CashFlow.STATUS, Op.EQUAL, "A")
            .filter("t." + CashFlow.FK_TASK_TYPE_KEY, Op.IN, dto.getFkTaskTypeKey())
            .filter("t." + CashFlow.FK_ACCOUNT_ID, Op.IN, dto.getFkCashNameId())
            .filter("t." + CashFlow.FK_COUNTER_AGENT_ID, Op.IN, dto.getFkCounterAgentId())
            .filter("t." + CashFlow.FK_PAYMENT_ROOT_KEY, Op.IN, dto.getFkPaymentRootKey())
            .filter("t." + CashFlow.ACTION_TYPE, Op.IN, dto.getActionType())
            .filter("t." + CashFlow.MAIN_TAX_TYPE, Op.IN, dto.getMainTaxType())
            .filter("t." + CashFlow.FK_CURRENCY_ID, Op.IN, dto.getFkCurrencyId())

            // Date range filter
            .filter("t." + CashFlow.OPERATION_DATE, Op.GREATER_THAN_OR_EQUAL, dto.getFromDate())
            .filter("t." + CashFlow.OPERATION_DATE, Op.LESS_THAN_OR_EQUAL, dto.getToDate())

            // ORDER BY
            .orderBy("t." + CashFlow.OPERATION_DATE, "DESC")

            // Pagination
            .page(dto.getPageNumber(), dto.getPageSize())
            .withCount()

            // EXECUTE
            .execute(sqlSession);

        // Nəticələri response-a əlavə et - getList() istifadə et
        response.put("flowList", result.getList());
        response.put("rowCount", result.getTotalCount());

        return response;
    }

    /**
     * CashFlow summary report - Cəmlər ilə
     */
    public Map<String, Object> getCashFlowSummary(CashFlowRequestDto dto) {
        Map<String, Object> response = new HashMap<>();

        SelectTable sumResult = MyBatisQuery
            .from(CashFlow.TABLE_NAME, "t")
            .select(
                Agg.SUM.apply("t." + CashFlow.TOTAL_PRICE_IN) + " as totalIn",
                Agg.SUM.apply("t." + CashFlow.TOTAL_PRICE_OUT) + " as totalOut",
                Agg.COUNT.apply("t." + CashFlow.ID) + " as recordCount"
            )
            .filter("t." + CashFlow.STATUS, Op.EQUAL, "A")
            .filter("t." + CashFlow.OPERATION_DATE, Op.GREATER_THAN_OR_EQUAL, dto.getFromDate())
            .filter("t." + CashFlow.OPERATION_DATE, Op.LESS_THAN_OR_EQUAL, dto.getToDate())
            .execute(sqlSession);

        // Nəticə yoxla
        if (!sumResult.getList().isEmpty()) {
            response.putAll(sumResult.getList().get(0));
        }

        return response;
    }
}
