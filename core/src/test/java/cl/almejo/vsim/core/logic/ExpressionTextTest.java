package cl.almejo.vsim.core.logic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExpressionTextTest {

    @Test
    void aSumOfProductsReadsAsTheAssistantWritesIt() {
        Expression expression = ExpressionParser.parseExpression("QS0'·x + QS1·x").expression().orElseThrow();

        assertThat(ExpressionText.of(expression)).isEqualTo("QS0'·x + QS1·x");
    }

    @Test
    void operationsInsideOthersGetParenthesesAndAComplementOfAnOperationToo() {
        Expression sum = new Expression.Or(List.of(new Expression.Variable("a"), new Expression.Variable("b")));
        Expression product = new Expression.And(List.of(sum, new Expression.Variable("c")));

        assertThat(ExpressionText.of(product)).isEqualTo("(a + b)·c");
        assertThat(ExpressionText.of(new Expression.Not(sum))).isEqualTo("(a + b)'");
        assertThat(ExpressionText.of(new Expression.Xor(List.of(sum, new Expression.Variable("c")))))
                .isEqualTo("(a + b) ⊕ c");
        assertThat(ExpressionText.of(new Expression.Constant(true))).isEqualTo("1");
    }

    @Test
    void theTextParsesBackToTheSameExpression() {
        Expression expression = ExpressionParser.parseExpression("(a ⊕ b)' + c·(d + e')").expression().orElseThrow();

        assertThat(ExpressionParser.parseExpression(ExpressionText.of(expression)).expression()).contains(expression);
    }
}
