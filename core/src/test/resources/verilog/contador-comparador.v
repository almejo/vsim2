// Camino de datos: contador de 4 bits que vuelve a 0 al llegar al limite,
// con una salida que avisa cuando la cuenta es igual o mayor que un umbral.
module contador_comparador (
    input        clk,
    input        reset,
    input        en,
    input  [3:0] limite,
    input  [3:0] umbral,
    output [3:0] cuenta,
    output       llego,
    output       sobre
);
    reg [3:0] valor;

    assign llego = (valor == limite);
    assign sobre = (valor >= umbral);

    always @(posedge clk or posedge reset) begin
        if (reset)
            valor <= 4'd0;
        else if (en) begin
            if (llego)
                valor <= 4'd0;
            else
                valor <= valor + 4'd1;
        end
    end

    assign cuenta = valor;
endmodule
