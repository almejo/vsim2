// Una maquina de estados escrita de una forma que el reconocedor de Yosys no detecta:
// el estado se usa tambien como dato (se suma y se saca por una salida).
module maquina_rara (
    input        clk,
    input        reset,
    input        go,
    output [1:0] fase,
    output       listo
);
    reg [1:0] estado;

    always @(posedge clk) begin
        if (reset)
            estado <= 2'd0;
        else if (go)
            estado <= estado + 2'd1;
    end

    assign fase  = estado;
    assign listo = (estado == 2'd3);
endmodule
