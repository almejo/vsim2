// ALU de 8 bits: suma, resta, and, or, xor y "menor que" con signo, segun op.
module alu_8 (
    input      [7:0] a,
    input      [7:0] b,
    input      [2:0] op,
    output reg [7:0] y,
    output           cero
);
    always @(*) begin
        case (op)
            3'd0: y = a + b;
            3'd1: y = a - b;
            3'd2: y = a & b;
            3'd3: y = a | b;
            3'd4: y = a ^ b;
            3'd5: y = {7'd0, $signed(a) < $signed(b)};
            default: y = 8'd0;
        endcase
    end

    assign cero = (y == 8'd0);
endmodule
