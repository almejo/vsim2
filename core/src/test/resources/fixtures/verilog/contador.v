// Contador de 4 bits con habilitacion (en) y reinicio asincronico (reset).
// Cuenta en cada flanco de subida del reloj mientras en valga 1.
module contador (
    input        clk,
    input        reset,
    input        en,
    output [3:0] cuenta
);
    reg [3:0] valor;

    always @(posedge clk or posedge reset) begin
        if (reset)
            valor <= 4'd0;
        else if (en)
            valor <= valor + 4'd1;
    end

    assign cuenta = valor;
endmodule
